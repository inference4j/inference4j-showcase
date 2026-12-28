package net.inference4j.showcase.core.nlp;

import io.github.inference4j.nlp.DebertaPromptInjectionDetector;
import io.github.inference4j.nlp.InjectionCheck;
import io.github.inference4j.nlp.PromptInjectionDetector;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;

public class PromptInjectionService {

	public record InjectionResponse(boolean injection, float probability, float threshold, long millis) {
	}

	private final LoadedModelCache cache;
	private final InferenceTimer timer;

	public PromptInjectionService(LoadedModelCache cache, InferenceTimer timer) {
		this.cache = cache;
		this.timer = timer;
	}

	public InjectionResponse check(String text) {
		if (text == null || text.isBlank()) {
			throw new BadRequestException("Enter a text");
		}
		PromptInjectionDetector detector = cache.get("prompt-injection",
				() -> DebertaPromptInjectionDetector.builder().modelSource(cache.modelSource()).build());
		var timed = timer.measure("prompt-injection", "prompt-injection", () -> detector.check(text));
		InjectionCheck check = timed.value();
		return new InjectionResponse(check.isInjection(), check.probability(), check.threshold(), timed.millis());
	}

}
