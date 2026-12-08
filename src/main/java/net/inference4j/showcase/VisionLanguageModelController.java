package net.inference4j.showcase;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.Supplier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.inference4j.genai.ModelSources;
import io.github.inference4j.genai.vision.VisionInput;
import io.github.inference4j.genai.vision.VisionLanguageModel;
import io.github.inference4j.generation.GenerationResult;
import io.github.inference4j.generation.GenerativeModel;

import jakarta.annotation.PreDestroy;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/genai/vision-language")
public class VisionLanguageModelController {

	private static final Map<String, Supplier<GenerativeModel>> MODELS = Map.of(
			"phi3-vision", ModelSources::phi3Vision,
			"qwen3-vl-2b", ModelSources::qwen3Vl2B);

	private final ModelCache cache;
	private final InferenceTimer timer;
	private final ExecutorService executor = Executors.newSingleThreadExecutor();

	public VisionLanguageModelController(ModelCache cache, InferenceTimer timer) {
		this.cache = cache;
		this.timer = timer;
	}

	@PostMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter generate(
			@RequestParam("image") MultipartFile file,
			@RequestParam("prompt") String prompt,
			@RequestParam(value = "model", defaultValue = "phi3-vision") String modelName) throws IOException {

		if (file.isEmpty()) {
			throw new IllegalArgumentException("Image file is required");
		}
		if (prompt == null || prompt.isBlank()) {
			throw new IllegalArgumentException("Prompt is required");
		}
		Supplier<GenerativeModel> preset = MODELS.get(modelName);
		if (preset == null) {
			throw new IllegalArgumentException("Unknown model: " + modelName);
		}

		String originalName = file.getOriginalFilename();
		String suffix = originalName != null && originalName.contains(".")
				? originalName.substring(originalName.lastIndexOf('.'))
				: ".jpg";
		Path tempFile = Files.createTempFile("vision-", suffix);
		file.transferTo(tempFile.toFile());

		VisionLanguageModel model = cache.get(modelName,
				() -> VisionLanguageModel.builder()
					.model(preset.get())
					.build());
		SseEmitter emitter = new SseEmitter(300_000L);

		executor.submit(() -> {
			try {
				InferenceTimer.Stream timing = timer.stream("vision-language", modelName, "tokens");
				GenerationResult result = model.generate(
						new VisionInput(tempFile, prompt), timing.wrap(token -> {
					try {
						emitter.send(SseEmitter.event().name("token").data(token));
					} catch (Exception e) {
						throw new RuntimeException(e);
					}
				}));
				timing.done(result.generatedTokens());
				emitter.send(SseEmitter.event().name("done").data(
					Map.of("tokenCount", result.generatedTokens(),
						   "durationMillis", result.duration().toMillis())
				));
				emitter.complete();
			} catch (Exception e) {
				try {
					emitter.send(SseEmitter.event().name("error").data(e.getMessage()));
				} catch (Exception ignored) {
				}
				emitter.completeWithError(e);
			} finally {
				try {
					Files.deleteIfExists(tempFile);
				} catch (IOException ignored) {
				}
			}
		});

		return emitter;
	}

	@PreDestroy
	void shutdown() {
		executor.shutdownNow();
	}

}
