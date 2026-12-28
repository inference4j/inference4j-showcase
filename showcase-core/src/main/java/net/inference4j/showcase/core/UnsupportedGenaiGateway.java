package net.inference4j.showcase.core;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.function.Consumer;

import net.inference4j.showcase.core.ShowcaseErrors.TokenEvent;
import net.inference4j.showcase.core.ShowcaseErrors.UnsupportedFeatureException;

/** Fallback {@link GenaiGateway} used when {@code :showcase-genai} is excluded (e.g. Quarkus native builds). */
public final class UnsupportedGenaiGateway implements GenaiGateway {

	private static final String MESSAGE = "onnxruntime-genai models require JVM mode";

	@Override
	public void validateTextGeneration(String model) {
		throw new UnsupportedFeatureException(MESSAGE);
	}

	@Override
	public void generateText(String model, String prompt, Consumer<TokenEvent> onToken, Consumer<DoneEvent> onDone) {
		throw new UnsupportedFeatureException(MESSAGE);
	}

	@Override
	public void validateVisionLanguage(long sizeBytes, String prompt, String model) {
		throw new UnsupportedFeatureException(MESSAGE);
	}

	@Override
	public void generateVisionLanguage(InputStream imageStream, String filename, String prompt, String model,
			Consumer<TokenEvent> onToken, Consumer<DoneEvent> onDone) {
		throw new UnsupportedFeatureException(MESSAGE);
	}

	@Override
	public String transcribeWhisper(Path audioFile) {
		throw new UnsupportedFeatureException(MESSAGE);
	}

}
