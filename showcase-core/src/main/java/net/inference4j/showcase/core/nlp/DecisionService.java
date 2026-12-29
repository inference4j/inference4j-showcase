package net.inference4j.showcase.core.nlp;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.inference4j.nlp.ChoiceAnswer;
import io.github.inference4j.nlp.ChoiceQuestion;
import io.github.inference4j.nlp.DecisionAnswer;
import io.github.inference4j.nlp.DecisionModel;
import io.github.inference4j.nlp.DecisionQuestion;
import io.github.inference4j.nlp.DecisionRequest;
import io.github.inference4j.nlp.GliclassDecisionModel;
import io.github.inference4j.nlp.ScaleAnswer;
import io.github.inference4j.nlp.ScaleQuestion;
import io.github.inference4j.nlp.YesNoAnswer;
import io.github.inference4j.nlp.YesNoQuestion;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;

public class DecisionService {

	public static final String CACHE_KEY = "decision-gliclass-v4-edge";

	public record OptionSpec(String key, String description) {
	}

	public record QuestionSpec(String id, String type, String text, List<OptionSpec> options, String yesWhen,
			String noWhen) {
	}

	public record DecisionPayload(String text, String instructions, List<QuestionSpec> questions) {
	}

	public record ScoreEntry(String label, float probability) {
	}

	public record AnswerView(String id, String type, String question, String winner, Boolean yesNoValue,
			Float yesProbability, Integer scaleIndex, Float expectedScore, float confidence, List<ScoreEntry> scores) {
	}

	public record DecisionResponse(List<AnswerView> answers, long millis, String model) {
	}

	private final LoadedModelCache cache;
	private final InferenceTimer timer;

	public DecisionService(LoadedModelCache cache, InferenceTimer timer) {
		this.cache = cache;
		this.timer = timer;
	}

	public DecisionResponse decide(DecisionPayload request) {
		if (request == null || request.text() == null || request.text().isBlank()) {
			throw new BadRequestException("Enter input text to evaluate");
		}
		if (request.questions() == null || request.questions().isEmpty()) {
			throw new BadRequestException("Add at least one decision question");
		}

		Map<String, DecisionQuestion> builtQuestions = new LinkedHashMap<>();
		DecisionRequest decisionRequest;
		try {
			DecisionRequest.Builder reqBuilder = DecisionRequest.builder(request.text().trim());
			String instructions = trimToNull(request.instructions());
			if (instructions != null) {
				reqBuilder.instructions(instructions);
			}

			for (QuestionSpec spec : request.questions()) {
				if (spec == null) {
					throw new BadRequestException("Question must not be null");
				}
				String id = trimToNull(spec.id());
				if (id == null) {
					throw new BadRequestException("Every question requires a non-blank ID");
				}
				if (builtQuestions.containsKey(id)) {
					throw new BadRequestException("Duplicate question ID: " + id);
				}
				String prompt = trimToNull(spec.text());
				if (prompt == null) {
					throw new BadRequestException("Question '" + id + "' requires non-blank prompt text");
				}
				DecisionQuestion question = buildQuestion(id, spec.type(), prompt, spec);
				builtQuestions.put(id, question);
				reqBuilder.question(id, question);
			}
			decisionRequest = reqBuilder.build();
		}
		catch (IllegalArgumentException ex) {
			throw new BadRequestException(ex.getMessage());
		}

		DecisionModel model = cache.get(CACHE_KEY,
				() -> GliclassDecisionModel.edge().modelSource(cache.modelSource()).build());
		var timed = timer.measure("decision", CACHE_KEY, () -> model.decide(decisionRequest));

		List<AnswerView> answerViews = new ArrayList<>();
		for (var entry : timed.value().answers().entrySet()) {
			String id = entry.getKey();
			DecisionQuestion question = builtQuestions.get(id);
			DecisionAnswer answer = entry.getValue();
			answerViews.add(toAnswerView(id, question, answer));
		}
		return new DecisionResponse(answerViews, timed.millis(), "GLiClass v4 Edge");
	}

	private static DecisionQuestion buildQuestion(String id, String rawType, String prompt, QuestionSpec spec) {
		String type = rawType == null ? "" : rawType.trim().toLowerCase(Locale.ROOT);
		return switch (type) {
			case "choice" -> buildChoice(id, prompt, spec.options());
			case "yes_no" -> YesNoQuestion.builder(prompt)
				.yesWhen(trimToNull(spec.yesWhen()))
				.noWhen(trimToNull(spec.noWhen()))
				.build();
			case "scale" -> buildScale(id, prompt, spec.options());
			default -> throw new BadRequestException("Unsupported question type: " + rawType);
		};
	}

	private static ChoiceQuestion buildChoice(String id, String prompt, List<OptionSpec> options) {
		if (options == null || options.size() < 2) {
			throw new BadRequestException("Choice question '" + id + "' requires at least two options");
		}
		ChoiceQuestion.Builder builder = ChoiceQuestion.builder(prompt);
		for (OptionSpec opt : options) {
			String key = opt == null ? null : trimToNull(opt.key());
			if (key == null) {
				throw new BadRequestException("Choice question '" + id + "' contains a blank option key");
			}
			builder.option(key, trimToNull(opt.description()));
		}
		return builder.build();
	}

	private static ScaleQuestion buildScale(String id, String prompt, List<OptionSpec> levels) {
		if (levels == null || levels.size() < 2) {
			throw new BadRequestException("Scale question '" + id + "' requires at least two levels");
		}
		ScaleQuestion.Builder builder = ScaleQuestion.builder(prompt);
		for (OptionSpec level : levels) {
			String label = level == null ? null : trimToNull(level.key());
			if (label == null) {
				throw new BadRequestException("Scale question '" + id + "' contains a blank level label");
			}
			builder.level(label, trimToNull(level.description()));
		}
		return builder.build();
	}

	private static AnswerView toAnswerView(String id, DecisionQuestion question, DecisionAnswer answer) {
		String prompt = question != null ? question.text() : id;
		if (answer instanceof ChoiceAnswer c) {
			List<ScoreEntry> scores = c.probabilities()
				.entrySet()
				.stream()
				.sorted(Map.Entry.<String, Float>comparingByValue().reversed())
				.map(e -> new ScoreEntry(e.getKey(), e.getValue()))
				.toList();
			return new AnswerView(id, "choice", prompt, c.choice(), null, null, null, null, c.confidence(), scores);
		}
		if (answer instanceof YesNoAnswer y) {
			float yesProb = clamp01(y.probability());
			float noProb = clamp01(1.0f - yesProb);
			List<ScoreEntry> scores = List.of(
					new ScoreEntry("Yes", yesProb),
					new ScoreEntry("No", noProb));
			return new AnswerView(id, "yes_no", prompt, y.value() ? "Yes" : "No", y.value(), yesProb,
					null, null, clamp01(y.confidence()), scores);
		}
		if (answer instanceof ScaleAnswer s) {
			List<ScoreEntry> scores = new ArrayList<>();
			if (question instanceof ScaleQuestion sq && sq.levels().size() == s.probabilities().size()) {
				for (int i = 0; i < sq.levels().size(); i++) {
					scores.add(new ScoreEntry(sq.levels().get(i).label(), s.probabilities().get(i)));
				}
			}
			else {
				for (int i = 0; i < s.probabilities().size(); i++) {
					scores.add(new ScoreEntry(String.valueOf(i + 1), s.probabilities().get(i)));
				}
			}
			return new AnswerView(id, "scale", prompt, s.label(), null, null, s.index(), s.expectedScore(),
					s.confidence(), scores);
		}
		throw new IllegalStateException("Unexpected DecisionAnswer type: " + answer.getClass().getName());
	}

	private static float clamp01(float value) {
		if (!Float.isFinite(value)) {
			return 0f;
		}
		return Math.max(0f, Math.min(1f, value));
	}

	private static String trimToNull(String value) {
		if (value == null) {
			return null;
		}
		String trimmed = value.trim();
		return trimmed.isEmpty() ? null : trimmed;
	}

}
