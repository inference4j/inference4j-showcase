package net.inference4j.showcase.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.function.Consumer;

import net.inference4j.showcase.core.ShowcaseErrors.TokenEvent;

/**
 * Optional boundary isolating {@code inference4j-genai} ({@code onnxruntime-genai}) so Quarkus native builds can
 * omit {@code :showcase-genai} cleanly and still serve the remaining 24 pages.
 */
public interface GenaiGateway {

	record DoneEvent(int tokenCount, long durationMillis) {
	}

	void validateTextGeneration(String model);

	void generateText(String model, String prompt, Consumer<TokenEvent> onToken, Consumer<DoneEvent> onDone);

	void validateVisionLanguage(long sizeBytes, String prompt, String model);

	void generateVisionLanguage(InputStream imageStream, String filename, String prompt, String model,
			Consumer<TokenEvent> onToken, Consumer<DoneEvent> onDone) throws IOException;

	String transcribeWhisper(Path audioFile);

}
