package net.inference4j.showcase.core.audio;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import io.github.inference4j.audio.PunctuatedSpeechRecognizer;
import io.github.inference4j.audio.SpeechRecognizer;
import io.github.inference4j.audio.Wav2Vec2Recognizer;
import io.github.inference4j.nlp.PunctCapSegModel;
import net.inference4j.showcase.core.GenaiGateway;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;

public class SpeechToTextService {

	public record SpeechToTextResponse(String text, String raw, long durationMillis) {
	}

	private final LoadedModelCache cache;
	private final InferenceTimer timer;
	private final GenaiGateway genai;

	public SpeechToTextService(LoadedModelCache cache, InferenceTimer timer, GenaiGateway genai) {
		this.cache = cache;
		this.timer = timer;
		this.genai = genai;
	}

	public SpeechToTextResponse transcribe(InputStream audioStream, String model) throws IOException {
		String resolvedModel = model == null || model.isBlank() ? "wav2vec2" : model;
		Path tmp = Files.createTempFile("speech-", ".wav");
		try {
			Files.copy(audioStream, tmp, StandardCopyOption.REPLACE_EXISTING);
			return switch (resolvedModel) {
				case "wav2vec2" -> timed("wav2vec2", wav2vec2(), tmp, null);
				case "wav2vec2-punctuated" -> punctuated(tmp);
				case "whisper" -> {
					long start = System.nanoTime();
					String text = genai.transcribeWhisper(tmp);
					yield new SpeechToTextResponse(text, null, (System.nanoTime() - start) / 1_000_000);
				}
				default -> throw new BadRequestException("Unknown model: " + resolvedModel);
			};
		}
		finally {
			Files.deleteIfExists(tmp);
		}
	}

	private SpeechToTextResponse punctuated(Path audio) {
		SpeechRecognizer recognizer = wav2vec2();
		PunctCapSegModel punctuation = cache.get("punct-cap-seg",
				() -> PunctCapSegModel.builder().modelSource(cache.modelSource()).stride(64).build());
		var punctuated = new PunctuatedSpeechRecognizer(recognizer, punctuation);
		String raw = timer.time("speech-to-text", "wav2vec2", () -> recognizer.transcribe(audio).text());
		return timed("wav2vec2+punct-cap-seg", punctuated, audio, raw);
	}

	private SpeechRecognizer wav2vec2() {
		return cache.get("wav2vec2", () -> Wav2Vec2Recognizer.builder().modelSource(cache.modelSource()).build());
	}

	private SpeechToTextResponse timed(String model, SpeechRecognizer recognizer, Path audio, String raw) {
		var timed = timer.measure("speech-to-text", model, () -> recognizer.transcribe(audio).text());
		return new SpeechToTextResponse(timed.value(), raw, timed.millis());
	}

}
