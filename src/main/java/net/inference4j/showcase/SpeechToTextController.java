package net.inference4j.showcase;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import io.github.inference4j.audio.PunctuatedSpeechRecognizer;
import io.github.inference4j.audio.SpeechRecognizer;
import io.github.inference4j.audio.Wav2Vec2Recognizer;
import io.github.inference4j.genai.audio.WhisperSpeechModel;
import io.github.inference4j.nlp.PunctCapSegModel;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/audio/speech-to-text")
public class SpeechToTextController {

	private final ModelCache cache;
	private final InferenceTimer timer;

	public SpeechToTextController(ModelCache cache, InferenceTimer timer) {
		this.cache = cache;
		this.timer = timer;
	}

	/**
	 * @param text           the transcript returned to the user
	 * @param raw            the recognizer's unformatted output, set only when punctuation was applied
	 * @param durationMillis time spent producing {@code text}
	 */
	public record SpeechToTextResponse(String text, String raw, long durationMillis) {
	}

	/**
	 * @param model {@code wav2vec2}, {@code wav2vec2-punctuated} or {@code whisper}
	 */
	@PostMapping
	public SpeechToTextResponse transcribe(@RequestParam("audio") MultipartFile file,
			@RequestParam(name = "model", defaultValue = "wav2vec2") String model) throws IOException {
		var tmp = Files.createTempFile("speech-", ".wav");
		try {
			file.transferTo(tmp);
			return switch (model) {
				case "wav2vec2" -> timed("wav2vec2", wav2vec2(), tmp, null);
				case "wav2vec2-punctuated" -> punctuated(tmp);
				case "whisper" -> whisper(tmp);
				default -> throw new IllegalArgumentException("Unknown model: " + model);
			};
		}
		finally {
			Files.deleteIfExists(tmp);
		}
	}

	private SpeechToTextResponse punctuated(Path audio) {
		SpeechRecognizer recognizer = wav2vec2();
		// stride lets transcripts longer than the model's 256-token window be formatted in full
		PunctCapSegModel punctuation = cache.get("punct-cap-seg",
				() -> PunctCapSegModel.builder().stride(64).build());
		// The cache owns both models, so this per-request decorator is deliberately not closed:
		// closing it would close the cached recognizer and punctuation model.
		var punctuated = new PunctuatedSpeechRecognizer(recognizer, punctuation);
		String raw = timer.time("speech-to-text", "wav2vec2", () -> recognizer.transcribe(audio).text());
		return timed("wav2vec2+punct-cap-seg", punctuated, audio, raw);
	}

	private SpeechToTextResponse whisper(Path audio) {
		WhisperSpeechModel whisper = cache.get("whisper-small",
				() -> WhisperSpeechModel.builder()
					.modelId("inference4j/whisper-small-genai")
					.build());
		var timed = timer.measure("speech-to-text", "whisper-small", () -> whisper.transcribe(audio).text());
		return new SpeechToTextResponse(timed.value(), null, timed.millis());
	}

	private SpeechRecognizer wav2vec2() {
		return cache.get("wav2vec2", () -> Wav2Vec2Recognizer.builder().build());
	}

	private SpeechToTextResponse timed(String model, SpeechRecognizer recognizer, Path audio, String raw) {
		var timed = timer.measure("speech-to-text", model, () -> recognizer.transcribe(audio).text());
		return new SpeechToTextResponse(timed.value(), raw, timed.millis());
	}

}
