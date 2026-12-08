package net.inference4j.showcase;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.inference4j.genai.ModelSources;
import io.github.inference4j.genai.nlp.TextGenerator;
import io.github.inference4j.generation.GenerationResult;

import jakarta.annotation.PreDestroy;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/genai/text-generation")
public class TextGenerationController {

	private static final Set<String> KNOWN_MODELS = Set.of("phi3", "deepseek");

	private final ModelCache cache;
	private final InferenceTimer timer;
	private final ExecutorService executor = Executors.newFixedThreadPool(2);

	public TextGenerationController(ModelCache cache, InferenceTimer timer) {
		this.cache = cache;
		this.timer = timer;
	}

	@PostMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter generate(@RequestBody GenerateRequest request) {
		String model = request.model();
		if (!KNOWN_MODELS.contains(model)) {
			throw new IllegalArgumentException("Unknown model: " + model);
		}

		TextGenerator generator = cache.get(model, () -> buildGenerator(model));
		SseEmitter emitter = new SseEmitter(300_000L);

		executor.submit(() -> {
			try {
				InferenceTimer.Stream timing = timer.stream("text-generation", model, "tokens");
				GenerationResult result = generator.generate(request.prompt(), timing.wrap(token -> {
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
			}
		});

		return emitter;
	}

	private TextGenerator buildGenerator(String model) {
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

	@PreDestroy
	void shutdown() {
		executor.shutdownNow();
	}

	record GenerateRequest(String prompt, String model) {}

}
