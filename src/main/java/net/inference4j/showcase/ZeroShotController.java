package net.inference4j.showcase;

import java.util.List;

import io.github.inference4j.nlp.DebertaZeroShotClassifier;
import io.github.inference4j.nlp.TextClassification;
import io.github.inference4j.nlp.ZeroShotTextClassifier;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/nlp/zero-shot")
public class ZeroShotController {

	private final ModelCache cache;
	private final InferenceTimer timer;

	public ZeroShotController(ModelCache cache, InferenceTimer timer) {
		this.cache = cache;
		this.timer = timer;
	}

	record ZeroShotRequest(String text, List<String> labels, String model, boolean multiLabel) {
	}

	record ZeroShotResponse(List<TextClassification> results, long millis, String model, String template) {
	}

	@PostMapping
	public ZeroShotResponse classify(@RequestBody ZeroShotRequest request) {
		List<String> labels = Labels.clean(request.labels());
		if (request.text() == null || request.text().isBlank() || labels.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a text and at least one label");
		}
		boolean large = "large".equals(request.model());
		// The template and the label mode are fixed per classifier, and each classifier loads its own model:
		// the page offers two models and two modes, so at most four are cached
		String key = "zero-shot-" + (large ? "large" : "base") + (request.multiLabel() ? "-multi" : "-single");
		ZeroShotTextClassifier classifier = cache.get(key,
				() -> (large ? DebertaZeroShotClassifier.large() : DebertaZeroShotClassifier.base())
						.multiLabel(request.multiLabel())
						.build());
		var timed = timer.measure("zero-shot", key, () -> classifier.classify(request.text(), labels));
		List<TextClassification> results = timed.value();
		long millis = timed.millis();
		return new ZeroShotResponse(results, millis, large ? "DeBERTa-v3 large" : "DeBERTa-v3 base",
				"This text is about {}.");
	}

}
