package net.inference4j.showcase.genai;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

import io.github.inference4j.genai.ModelSources;
import io.github.inference4j.genai.audio.WhisperSpeechModel;
import io.github.inference4j.genai.nlp.TextGenerator;
import io.github.inference4j.genai.vision.VisionInput;
import io.github.inference4j.genai.vision.VisionLanguageModel;
import io.github.inference4j.generation.GenerationResult;
import io.github.inference4j.generation.GenerativeModel;
import net.inference4j.showcase.core.GenaiGateway;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;
import net.inference4j.showcase.core.ShowcaseErrors.TokenEvent;

/** JVM-only {@link GenaiGateway} backed by {@code inference4j-genai} ({@code onnxruntime-genai}). */
public class OnnxGenaiGateway implements GenaiGateway {

	private static final Set<String> TEXT_MODELS = Set.of("phi3", "deepseek");

	private static final Map<String, Supplier<GenerativeModel>> VISION_MODELS = Map.of(
			"phi3-vision", ModelSources::phi3Vision,
			"qwen3-vl-2b", ModelSources::qwen3Vl2B);

	private final LoadedModelCache cache;
	private final InferenceTimer timer;

	public OnnxGenaiGateway(LoadedModelCache cache, InferenceTimer timer) {
		this.cache = cache;
		this.timer = timer;
	}

	@Override
	public void validateTextGeneration(String model) {
		if (model == null || !TEXT_MODELS.contains(model)) {
			throw new BadRequestException("Unknown model: " + model);
		}
	}

	@Override
	public void generateText(String model, String prompt, Consumer<TokenEvent> onToken, Consumer<DoneEvent> onDone) {
		validateTextGeneration(model);
		TextGenerator generator = cache.get(model, () -> buildTextGenerator(model));
		InferenceTimer.Stream timing = timer.stream("text-generation", model, "tokens");
		GenerationResult result = generator.generate(prompt,
				timing.wrap(token -> onToken.accept(new TokenEvent(token))));
		timing.done(result.generatedTokens());
		onDone.accept(new DoneEvent(result.generatedTokens(), result.duration().toMillis()));
	}

	@Override
	public void validateVisionLanguage(long sizeBytes, String prompt, String model) {
		if (sizeBytes <= 0) {
			throw new BadRequestException("Image file is required");
		}
		if (prompt == null || prompt.isBlank()) {
			throw new BadRequestException("Prompt is required");
		}
		String resolved = model == null || model.isBlank() ? "phi3-vision" : model;
		if (!VISION_MODELS.containsKey(resolved)) {
			throw new BadRequestException("Unknown model: " + resolved);
		}
	}

	@Override
	public void generateVisionLanguage(InputStream imageStream, String filename, String prompt, String model,
			Consumer<TokenEvent> onToken, Consumer<DoneEvent> onDone) throws IOException {
		String resolved = model == null || model.isBlank() ? "phi3-vision" : model;
		Supplier<GenerativeModel> preset = VISION_MODELS.get(resolved);
		if (preset == null) {
			throw new BadRequestException("Unknown model: " + resolved);
		}
		String suffix = ".jpg";
		if (filename != null) {
			int dot = filename.lastIndexOf('.');
			if (dot >= 0) {
				String ext = filename.substring(dot + 1);
				if (ext.matches("[a-zA-Z0-9]{1,8}")) {
					suffix = "." + ext;
				}
			}
		}
		Path tempFile = Files.createTempFile("vision-", suffix);
		try {
			Files.copy(imageStream, tempFile, StandardCopyOption.REPLACE_EXISTING);
			VisionLanguageModel vlm = cache.get(resolved,
					() -> VisionLanguageModel.builder().model(preset.get()).build());
			InferenceTimer.Stream timing = timer.stream("vision-language", resolved, "tokens");
			GenerationResult result = vlm.generate(new VisionInput(tempFile, prompt),
					timing.wrap(token -> onToken.accept(new TokenEvent(token))));
			timing.done(result.generatedTokens());
			onDone.accept(new DoneEvent(result.generatedTokens(), result.duration().toMillis()));
		}
		finally {
			Files.deleteIfExists(tempFile);
		}
	}

	@Override
	public String transcribeWhisper(Path audioFile) {
		WhisperSpeechModel whisper = cache.get("whisper-small",
				() -> WhisperSpeechModel.builder()
					.modelSource(cache.modelSource())
					.modelId("inference4j/whisper-small-genai")
					.build());
		return timer.measure("speech-to-text", "whisper-small", () -> whisper.transcribe(audioFile).text()).value();
	}

	private static TextGenerator buildTextGenerator(String model) {
		var source = switch (model) {
			case "deepseek" -> ModelSources.deepSeekR1_1_5B();
			default -> ModelSources.phi3Mini();
		};
		return TextGenerator.builder()
			.model(source)
			.maxLength(512)
			.temperature(0.7)
			.build();
	}

}
