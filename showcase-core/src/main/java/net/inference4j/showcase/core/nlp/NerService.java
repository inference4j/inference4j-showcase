package net.inference4j.showcase.core.nlp;

import java.util.List;

import io.github.inference4j.nlp.BertNerRecognizer;
import io.github.inference4j.nlp.GlinerEntityRecognizer;
import io.github.inference4j.nlp.NamedEntity;
import io.github.inference4j.nlp.NamedEntityRecognizer;
import io.github.inference4j.nlp.ZeroShotEntityRecognizer;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.Labels;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;

public class NerService {

	public record NerRequest(String text, String model, List<String> labels) {
	}

	public record NerResponse(List<NamedEntity> entities, long millis, String model) {
	}

	private final LoadedModelCache cache;
	private final InferenceTimer timer;

	public NerService(LoadedModelCache cache, InferenceTimer timer) {
		this.cache = cache;
		this.timer = timer;
	}

	public NerResponse recognize(NerRequest request) {
		if (request == null || request.text() == null || request.text().isBlank()) {
			throw new BadRequestException("Enter a text");
		}
		if ("gliner".equals(request.model())) {
			List<String> labels = Labels.clean(request.labels());
			if (labels.isEmpty()) {
				throw new BadRequestException("Enter at least one label");
			}
			ZeroShotEntityRecognizer recognizer = cache.get("gliner-small",
					() -> GlinerEntityRecognizer.small().modelSource(cache.modelSource()).build());
			var timed = timer.measure("ner", "gliner-small", () -> recognizer.recognize(request.text(), labels));
			return new NerResponse(timed.value(), timed.millis(), "GLiNER small v2.1");
		}
		NamedEntityRecognizer recognizer = cache.get("distilbert-ner",
				() -> BertNerRecognizer.builder().modelSource(cache.modelSource()).build());
		var timed = timer.measure("ner", "distilbert-ner", () -> recognizer.recognize(request.text()));
		return new NerResponse(timed.value(), timed.millis(), "DistilBERT NER");
	}

}
