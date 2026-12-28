package net.inference4j.showcase.core.nlp;

import java.util.List;

import io.github.inference4j.nlp.DistilBertTextClassifier;
import io.github.inference4j.nlp.TextClassification;
import io.github.inference4j.nlp.TextClassifier;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.LoadedModelCache;

public class SentimentService {

	private final LoadedModelCache cache;
	private final InferenceTimer timer;

	public SentimentService(LoadedModelCache cache, InferenceTimer timer) {
		this.cache = cache;
		this.timer = timer;
	}

	public List<TextClassification> analyze(String text) {
		TextClassifier classifier = cache.get("distilbert-sentiment",
				() -> DistilBertTextClassifier.builder().modelSource(cache.modelSource()).build());
		return timer.time("sentiment", "distilbert-sentiment", () -> classifier.classify(text));
	}

}
