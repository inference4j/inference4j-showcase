package net.inference4j.showcase.core.nlp;

import java.util.List;

import io.github.inference4j.nlp.DebertaZeroShotClassifier;
import io.github.inference4j.nlp.TextClassification;
import io.github.inference4j.nlp.ZeroShotTextClassifier;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.Labels;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;

public class ZeroShotService {

	public record ZeroShotRequest(String text, List<String> labels, String model, boolean multiLabel) {
	}

	public record ZeroShotResponse(List<TextClassification> results, long millis, String model, String template) {
	}

	private final LoadedModelCache cache;
	private final InferenceTimer timer;

	public ZeroShotService(LoadedModelCache cache, InferenceTimer timer) {
		this.cache = cache;
		this.timer = timer;
	}

	public ZeroShotResponse classify(ZeroShotRequest request) {
		List<String> labels = request == null ? List.of() : Labels.clean(request.labels());
		if (request == null || request.text() == null || request.text().isBlank() || labels.isEmpty()) {
			throw new BadRequestException("Enter a text and at least one label");
		}
		boolean large = "large".equals(request.model());
		String key = "zero-shot-" + (large ? "large" : "base") + (request.multiLabel() ? "-multi" : "-single");
		ZeroShotTextClassifier classifier = cache.get(key,
				() -> (large ? DebertaZeroShotClassifier.large() : DebertaZeroShotClassifier.base())
					.modelSource(cache.modelSource())
					.multiLabel(request.multiLabel())
					.build());
		var timed = timer.measure("zero-shot", key, () -> classifier.classify(request.text(), labels));
		return new ZeroShotResponse(timed.value(), timed.millis(), large ? "DeBERTa-v3 large" : "DeBERTa-v3 base",
				"This text is about {}.");
	}

}
