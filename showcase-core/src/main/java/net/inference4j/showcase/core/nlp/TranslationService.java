package net.inference4j.showcase.core.nlp;

import java.util.Set;
import java.util.function.Consumer;

import io.github.inference4j.generation.GenerationResult;
import io.github.inference4j.nlp.MarianTranslator;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;
import net.inference4j.showcase.core.ShowcaseErrors.TokenEvent;

public class TranslationService {

	private static final Set<String> KNOWN_TARGETS = Set.of("fr", "de", "es");

	public record TranslateRequest(String text, String target) {
	}

	public record DoneEvent(int tokenCount, long durationMillis) {
	}

	private final LoadedModelCache cache;
	private final InferenceTimer timer;

	public TranslationService(LoadedModelCache cache, InferenceTimer timer) {
		this.cache = cache;
		this.timer = timer;
	}

	public String validateTarget(TranslateRequest request) {
		String target = request != null && request.target() != null ? request.target() : "fr";
		if (!KNOWN_TARGETS.contains(target)) {
			throw new BadRequestException("Unknown target language: " + target);
		}
		return target;
	}

	public void translate(TranslateRequest request, Consumer<TokenEvent> onToken, Consumer<DoneEvent> onDone) {
		String target = validateTarget(request);
		String key = "opus-mt-en-" + target;
		MarianTranslator translator = cache.get(key,
				() -> MarianTranslator.builder()
					.modelSource(cache.modelSource())
					.modelId("inference4j/opus-mt-en-" + target)
					.maxNewTokens(200)
					.build());
		InferenceTimer.Stream timing = timer.stream("translation", key, "tokens");
		GenerationResult result = translator.translate(request.text(),
				timing.wrap(token -> onToken.accept(new TokenEvent(token))));
		timing.done(result.generatedTokens());
		onDone.accept(new DoneEvent(result.generatedTokens(), result.duration().toMillis()));
	}

}
