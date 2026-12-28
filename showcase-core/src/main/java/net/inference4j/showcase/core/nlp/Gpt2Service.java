package net.inference4j.showcase.core.nlp;

import java.util.Set;
import java.util.function.Consumer;

import io.github.inference4j.generation.GenerationResult;
import io.github.inference4j.nlp.OnnxTextGenerator;
import io.github.inference4j.nlp.TextGenerator;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;
import net.inference4j.showcase.core.ShowcaseErrors.TokenEvent;

public class Gpt2Service {

	private static final Set<String> KNOWN_MODELS = Set.of("gpt2", "smollm2", "smollm2-1.7b", "qwen2", "tinyllama");

	public record GenerateRequest(String prompt, String model) {
	}

	public record DoneEvent(int tokenCount, long durationMillis) {
	}

	private final LoadedModelCache cache;
	private final InferenceTimer timer;

	public Gpt2Service(LoadedModelCache cache, InferenceTimer timer) {
		this.cache = cache;
		this.timer = timer;
	}

	public String validateModel(GenerateRequest request) {
		String model = request != null && request.model() != null ? request.model() : "gpt2";
		if (!KNOWN_MODELS.contains(model)) {
			throw new BadRequestException("Unknown model: " + model);
		}
		return model;
	}

	public void generate(GenerateRequest request, Consumer<TokenEvent> onToken, Consumer<DoneEvent> onDone) {
		String model = validateModel(request);
		TextGenerator generator = cache.get(model, () -> buildGenerator(model));
		InferenceTimer.Stream timing = timer.stream("gpt2", model, "tokens");
		GenerationResult result = generator.generate(request.prompt(),
				timing.wrap(token -> onToken.accept(new TokenEvent(token))));
		timing.done(result.generatedTokens());
		onDone.accept(new DoneEvent(result.generatedTokens(), result.duration().toMillis()));
	}

	private OnnxTextGenerator buildGenerator(String model) {
		OnnxTextGenerator.Builder builder = switch (model) {
			case "smollm2" -> OnnxTextGenerator.smolLM2();
			case "smollm2-1.7b" -> OnnxTextGenerator.smolLM2_1_7B();
			case "qwen2" -> OnnxTextGenerator.qwen2();
			case "tinyllama" -> OnnxTextGenerator.tinyLlama();
			default -> OnnxTextGenerator.gpt2();
		};
		return builder.modelSource(cache.modelSource()).maxNewTokens(256).temperature(0.8f).topK(50).topP(0.9f).build();
	}

}
