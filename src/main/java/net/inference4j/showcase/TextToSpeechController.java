package net.inference4j.showcase;

import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

import io.github.inference4j.audio.KittenSynthesizer;
import io.github.inference4j.audio.KokoroSynthesizer;
import io.github.inference4j.audio.SpeechOptions;
import io.github.inference4j.audio.SpeechSynthesizer;
import io.github.inference4j.audio.Voice;
import io.github.inference4j.phonemizer.EnglishPhonemizer;
import io.github.inference4j.phonemizer.Phonemizer;
import io.github.inference4j.preprocessing.audio.AudioData;
import io.github.inference4j.preprocessing.audio.AudioWriter;

import jakarta.annotation.PreDestroy;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Text to speech with Kitten TTS 2 nano or Kokoro 82M. Both synthesizers share one {@link EnglishPhonemizer}, which
 * this controller owns: the synthesizers live in the {@link ModelCache} and do not close a phonemizer passed to them.
 */
@RestController
@RequestMapping("/api/audio/text-to-speech")
public class TextToSpeechController {

	static final int MAX_TEXT_LENGTH = 5000;

	static final float MIN_SPEED = 0.5f;

	static final float MAX_SPEED = 2f;

	/**
	 * @param defaultVoice the synthesizer's default voice
	 * @param pauseMillis  the silence the synthesizer puts between chunks, so the page can join streamed chunks into
	 *                     the same audio a one-shot call returns
	 * @param factory      builds the synthesizer around the shared phonemizer
	 */
	private record Preset(String defaultVoice, int pauseMillis, Function<Phonemizer, SpeechSynthesizer> factory) {
	}

	private static final Map<String, Preset> PRESETS = Map.of(
			"kitten", new Preset("eleanor", 150, p -> KittenSynthesizer.builder().phonemizer(p).build()),
			"kokoro", new Preset("af_heart", 0, p -> KokoroSynthesizer.builder().phonemizer(p).build()));

	private final ModelCache cache;
	private final InferenceTimer timer;
	private final ExecutorService executor = Executors.newFixedThreadPool(2);
	private EnglishPhonemizer phonemizer;

	public TextToSpeechController(ModelCache cache, InferenceTimer timer) {
		this.cache = cache;
		this.timer = timer;
	}

	/**
	 * @param text  the text to speak
	 * @param model {@code kitten} (default) or {@code kokoro}
	 * @param voice a voice id from {@code /voices}, or {@code null} for the model's default
	 * @param speed speaking rate from 0.5 to 2, or {@code null} for 1
	 */
	public record SpeechRequest(String text, String model, String voice, Float speed) {
	}

	/** @param accent "American" or "British", from the voice's locale */
	public record VoiceView(String id, String name, String description, String accent) {
	}

	public record VoicesResponse(String model, String defaultVoice, List<VoiceView> voices) {
	}

	/**
	 * @param wav             the chunk's audio as a base64 WAV file
	 * @param audioMillis     the chunk's audio length
	 * @param elapsedMillis   time from the start of the request until the chunk was ready
	 */
	public record ChunkEvent(int index, String text, String phonemes, String wav, long audioMillis,
			long elapsedMillis) {
	}

	public record DoneEvent(int chunks, long audioMillis, long synthesisMillis, int pauseMillis) {
	}

	@GetMapping("/voices")
	public VoicesResponse voices(@RequestParam(name = "model", defaultValue = "kitten") String model) {
		Preset preset = preset(model);
		List<VoiceView> voices = synthesizer(model, preset).voices().stream().map(TextToSpeechController::view).toList();
		return new VoicesResponse(model, preset.defaultVoice(), voices);
	}

	/** The whole text as one WAV file, with the synthesis time and audio length in response headers. */
	@PostMapping(produces = "audio/wav")
	public ResponseEntity<byte[]> speak(@RequestBody SpeechRequest request) {
		String model = modelOf(request);
		Preset preset = preset(model);
		SpeechOptions options = options(request);
		SpeechSynthesizer synthesizer = synthesizer(model, preset);
		InferenceTimer.Timed<AudioData> timed;
		try {
			timed = timer.measure("text-to-speech", "tts-" + model, () -> synthesizer.synthesize(request.text(), options));
		}
		catch (IllegalArgumentException e) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
		}
		AudioData audio = timed.value();
		long synthesisMillis = timed.millis();
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType("audio/wav"))
			.header("X-Synthesis-Millis", Long.toString(synthesisMillis))
			.header("X-Audio-Millis", Long.toString(millis(audio)))
			.body(AudioWriter.toBytes(audio));
	}

	/**
	 * Streams the speech chunk by chunk as server-sent events: {@code chunk} ({@link ChunkEvent}) as each chunk is
	 * ready, then {@code done} ({@link DoneEvent}), or {@code error} with a message.
	 */
	@PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter stream(@RequestBody SpeechRequest request) {
		String model = modelOf(request);
		Preset preset = preset(model);
		SpeechOptions options = options(request);
		SseEmitter emitter = new SseEmitter(300_000L);
		long start = System.nanoTime();

		executor.submit(() -> {
			try {
				SpeechSynthesizer synthesizer = synthesizer(model, preset);
				AtomicInteger chunks = new AtomicInteger();
				AtomicLong audioMillis = new AtomicLong();
				InferenceTimer.Stream timing = timer.stream("text-to-speech", "tts-" + model, "chunks");
				synthesizer.synthesize(request.text(), options, timing.wrap(chunk -> {
					long chunkMillis = millis(chunk.audio());
					chunks.incrementAndGet();
					audioMillis.addAndGet(chunkMillis);
					String wav = Base64.getEncoder().encodeToString(AudioWriter.toBytes(chunk.audio()));
					try {
						emitter.send(SseEmitter.event().name("chunk").data(new ChunkEvent(chunk.index(), chunk.text(),
								chunk.phonemes(), wav, chunkMillis, (System.nanoTime() - start) / 1_000_000)));
					}
					catch (Exception e) {
						// the page went away: stop synthesizing
						throw new RuntimeException(e);
					}
				}));
				timing.done();
				long pauses = (long) preset.pauseMillis() * Math.max(0, chunks.get() - 1);
				emitter.send(SseEmitter.event().name("done").data(new DoneEvent(chunks.get(),
						audioMillis.get() + pauses, (System.nanoTime() - start) / 1_000_000, preset.pauseMillis())));
				emitter.complete();
			}
			catch (Exception e) {
				try {
					emitter.send(SseEmitter.event().name("error").data(String.valueOf(e.getMessage())));
				}
				catch (Exception ignored) {
				}
				emitter.completeWithError(e);
			}
		});

		return emitter;
	}

	private static String modelOf(SpeechRequest request) {
		if (request.text() == null || request.text().isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a text");
		}
		if (request.text().length() > MAX_TEXT_LENGTH) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"Text is longer than " + MAX_TEXT_LENGTH + " characters");
		}
		return request.model() != null ? request.model() : "kitten";
	}

	private static Preset preset(String model) {
		Preset preset = PRESETS.get(model);
		if (preset == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown model: " + model);
		}
		return preset;
	}

	private static SpeechOptions options(SpeechRequest request) {
		Float speed = request.speed();
		if (speed != null && !(speed >= MIN_SPEED && speed <= MAX_SPEED)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"Speed must be between " + MIN_SPEED + " and " + MAX_SPEED);
		}
		String voice = request.voice() == null || request.voice().isBlank() ? null : request.voice();
		return new SpeechOptions(voice, speed);
	}

	private SpeechSynthesizer synthesizer(String model, Preset preset) {
		return cache.get("tts-" + model, () -> preset.factory().apply(phonemizer()));
	}

	private synchronized EnglishPhonemizer phonemizer() {
		if (phonemizer == null) {
			phonemizer = EnglishPhonemizer.builder().build();
		}
		return phonemizer;
	}

	private static VoiceView view(Voice voice) {
		String accent = switch (voice.locale().getCountry()) {
			case "US" -> "American";
			case "GB" -> "British";
			default -> voice.locale().getDisplayName(Locale.US);
		};
		return new VoiceView(voice.id(), voice.name(), voice.description(), accent);
	}

	private static long millis(AudioData audio) {
		return audio.samples().length * 1000L / audio.sampleRate();
	}

	@PreDestroy
	synchronized void shutdown() {
		executor.shutdownNow();
		if (phonemizer != null) {
			phonemizer.close();
		}
	}

}
