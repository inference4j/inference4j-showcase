package net.inference4j.showcase.core.audio;

import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.BiFunction;

import io.github.inference4j.audio.KittenSynthesizer;
import io.github.inference4j.audio.KokoroSynthesizer;
import io.github.inference4j.audio.SpeechOptions;
import io.github.inference4j.audio.SpeechSynthesizer;
import io.github.inference4j.audio.Voice;
import io.github.inference4j.model.ModelSource;
import io.github.inference4j.phonemizer.EnglishPhonemizer;
import io.github.inference4j.phonemizer.Phonemizer;
import io.github.inference4j.preprocessing.audio.AudioData;
import io.github.inference4j.preprocessing.audio.AudioWriter;
import net.inference4j.showcase.core.BinaryPayload;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;

/**
 * Text to speech with Kitten TTS 2 nano or Kokoro 82M. Both synthesizers share one {@link EnglishPhonemizer}, which
 * this service owns: the synthesizers live in {@link LoadedModelCache} and do not close a phonemizer passed to them.
 */
public class TextToSpeechService implements AutoCloseable {

	public static final int MAX_TEXT_LENGTH = 5000;

	public static final float MIN_SPEED = 0.5f;

	public static final float MAX_SPEED = 2f;

	private record Preset(String defaultVoice, int pauseMillis,
			BiFunction<ModelSource, Phonemizer, SpeechSynthesizer> factory) {
	}

	private static final Map<String, Preset> PRESETS = Map.of(
			"kitten", new Preset("eleanor", 150,
					(src, p) -> KittenSynthesizer.builder().modelSource(src).phonemizer(p).build()),
			"kokoro", new Preset("af_heart", 0,
					(src, p) -> KokoroSynthesizer.builder().modelSource(src).phonemizer(p).build()));

	public record SpeechRequest(String text, String model, String voice, Float speed) {
	}

	public record VoiceView(String id, String name, String description, String accent) {
	}

	public record VoicesResponse(String model, String defaultVoice, List<VoiceView> voices) {
	}

	public record ChunkEvent(int index, String text, String phonemes, String wav, long audioMillis,
			long elapsedMillis) {
	}

	public record DoneEvent(int chunks, long audioMillis, long synthesisMillis, int pauseMillis) {
	}

	private final LoadedModelCache cache;
	private final InferenceTimer timer;
	private EnglishPhonemizer phonemizer;

	public TextToSpeechService(LoadedModelCache cache, InferenceTimer timer) {
		this.cache = cache;
		this.timer = timer;
	}

	public VoicesResponse voices(String model) {
		String resolved = model == null || model.isBlank() ? "kitten" : model;
		Preset preset = preset(resolved);
		List<VoiceView> voices = synthesizer(resolved, preset).voices().stream().map(TextToSpeechService::view).toList();
		return new VoicesResponse(resolved, preset.defaultVoice(), voices);
	}

	public BinaryPayload speak(SpeechRequest request) {
		String model = modelOf(request);
		Preset preset = preset(model);
		SpeechOptions options = options(request);
		SpeechSynthesizer synthesizer = synthesizer(model, preset);
		InferenceTimer.Timed<AudioData> timed;
		try {
			timed = timer.measure("text-to-speech", "tts-" + model, () -> synthesizer.synthesize(request.text(), options));
		}
		catch (IllegalArgumentException e) {
			throw new BadRequestException(e.getMessage(), e);
		}
		AudioData audio = timed.value();
		return new BinaryPayload(AudioWriter.toBytes(audio), "audio/wav", Map.of(
				"X-Synthesis-Millis", Long.toString(timed.millis()),
				"X-Audio-Millis", Long.toString(millis(audio))));
	}

	public void validateStream(SpeechRequest request) {
		preset(modelOf(request));
		options(request);
	}

	public void stream(SpeechRequest request, Consumer<ChunkEvent> onChunk, Consumer<DoneEvent> onDone) {
		String model = modelOf(request);
		Preset preset = preset(model);
		SpeechOptions options = options(request);
		long start = System.nanoTime();

		SpeechSynthesizer synthesizer = synthesizer(model, preset);
		AtomicInteger chunks = new AtomicInteger();
		AtomicLong audioMillis = new AtomicLong();
		InferenceTimer.Stream timing = timer.stream("text-to-speech", "tts-" + model, "chunks");
		synthesizer.synthesize(request.text(), options, timing.wrap(chunk -> {
			long chunkMillis = millis(chunk.audio());
			chunks.incrementAndGet();
			audioMillis.addAndGet(chunkMillis);
			String wav = Base64.getEncoder().encodeToString(AudioWriter.toBytes(chunk.audio()));
			onChunk.accept(new ChunkEvent(chunk.index(), chunk.text(), chunk.phonemes(), wav, chunkMillis,
					(System.nanoTime() - start) / 1_000_000));
		}));
		timing.done();
		long pauses = (long) preset.pauseMillis() * Math.max(0, chunks.get() - 1);
		onDone.accept(new DoneEvent(chunks.get(), audioMillis.get() + pauses,
				(System.nanoTime() - start) / 1_000_000, preset.pauseMillis()));
	}

	private static String modelOf(SpeechRequest request) {
		if (request == null || request.text() == null || request.text().isBlank()) {
			throw new BadRequestException("Enter a text");
		}
		if (request.text().length() > MAX_TEXT_LENGTH) {
			throw new BadRequestException("Text is longer than " + MAX_TEXT_LENGTH + " characters");
		}
		return request.model() != null ? request.model() : "kitten";
	}

	private static Preset preset(String model) {
		Preset preset = PRESETS.get(model);
		if (preset == null) {
			throw new BadRequestException("Unknown model: " + model);
		}
		return preset;
	}

	private static SpeechOptions options(SpeechRequest request) {
		Float speed = request.speed();
		if (speed != null && !(speed >= MIN_SPEED && speed <= MAX_SPEED)) {
			throw new BadRequestException("Speed must be between " + MIN_SPEED + " and " + MAX_SPEED);
		}
		String voice = request.voice() == null || request.voice().isBlank() ? null : request.voice();
		return new SpeechOptions(voice, speed);
	}

	private SpeechSynthesizer synthesizer(String model, Preset preset) {
		return cache.get("tts-" + model, () -> preset.factory().apply(cache.modelSource(), phonemizer()));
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

	@Override
	public synchronized void close() {
		if (phonemizer != null) {
			phonemizer.close();
			phonemizer = null;
		}
	}

}
