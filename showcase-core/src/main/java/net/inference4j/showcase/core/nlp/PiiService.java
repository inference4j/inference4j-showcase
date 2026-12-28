package net.inference4j.showcase.core.nlp;

import java.util.List;
import java.util.Locale;

import io.github.inference4j.nlp.GlinerEntityRecognizer;
import io.github.inference4j.nlp.NamedEntity;
import io.github.inference4j.nlp.ZeroShotEntityRecognizer;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.Labels;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;

public class PiiService {

	public record PiiRequest(String text, List<String> labels) {
	}

	public record PiiResponse(List<NamedEntity> entities, String redacted, long millis) {
	}

	private final LoadedModelCache cache;
	private final InferenceTimer timer;

	public PiiService(LoadedModelCache cache, InferenceTimer timer) {
		this.cache = cache;
		this.timer = timer;
	}

	public PiiResponse detect(PiiRequest request) {
		List<String> labels = request == null ? List.of() : Labels.clean(request.labels());
		if (request == null || request.text() == null || request.text().isBlank() || labels.isEmpty()) {
			throw new BadRequestException("Enter a text and pick at least one type");
		}
		// 0.3 is the threshold the PII model's authors recommend
		ZeroShotEntityRecognizer recognizer = cache.get("gliner-pii",
				() -> GlinerEntityRecognizer.pii().modelSource(cache.modelSource()).threshold(0.3f).build());
		var timed = timer.measure("pii", "gliner-pii", () -> recognizer.recognize(request.text(), labels));
		List<NamedEntity> entities = timed.value();
		return new PiiResponse(entities, redact(request.text(), entities), timed.millis());
	}

	/** Replaces each entity with its label, e.g. {@code [PHONE_NUMBER]}. Entities never overlap. */
	public static String redact(String text, List<NamedEntity> entities) {
		StringBuilder redacted = new StringBuilder();
		int cursor = 0;
		for (NamedEntity entity : entities) {
			redacted.append(text, cursor, entity.start())
				.append('[')
				.append(entity.label().toUpperCase(Locale.ROOT).replaceAll("\\W+", "_"))
				.append(']');
			cursor = entity.end();
		}
		return redacted.append(text.substring(cursor)).toString();
	}

}
