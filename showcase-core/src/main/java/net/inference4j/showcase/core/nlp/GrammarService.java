package net.inference4j.showcase.core.nlp;

import io.github.inference4j.generation.GenerationResult;
import io.github.inference4j.nlp.CoeditGrammarCorrector;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.LoadedModelCache;

public class GrammarService {

	public record CorrectionResult(String corrected, int tokens, long durationMs) {
	}

	private final LoadedModelCache cache;
	private final InferenceTimer timer;

	public GrammarService(LoadedModelCache cache, InferenceTimer timer) {
		this.cache = cache;
		this.timer = timer;
	}

	public CorrectionResult correct(String text) {
		var corrector = cache.get("coedit-base",
				() -> CoeditGrammarCorrector.coeditBase().modelSource(cache.modelSource()).build());
		GenerationResult result = timer.time("grammar", "coedit-base", () -> corrector.correct(text, token -> {
		}));
		return new CorrectionResult(result.text(), result.generatedTokens(), result.duration().toMillis());
	}

}
