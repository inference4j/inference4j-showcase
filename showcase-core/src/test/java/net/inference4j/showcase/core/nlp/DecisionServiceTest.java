package net.inference4j.showcase.core.nlp;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import io.github.inference4j.nlp.ChoiceAnswer;
import io.github.inference4j.nlp.ChoiceQuestion;
import io.github.inference4j.nlp.DecisionAnswer;
import io.github.inference4j.nlp.DecisionModel;
import io.github.inference4j.nlp.DecisionRequest;
import io.github.inference4j.nlp.Decisions;
import io.github.inference4j.nlp.ScaleAnswer;
import io.github.inference4j.nlp.ScaleQuestion;
import io.github.inference4j.nlp.YesNoAnswer;
import io.github.inference4j.nlp.YesNoQuestion;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DecisionServiceTest {

	private LoadedModelCache cache;
	private DecisionService service;
	private AtomicReference<DecisionRequest> captured;

	@BeforeEach
	void setUp() {
		cache = new LoadedModelCache(Duration.ofMinutes(10));
		captured = new AtomicReference<>();
		service = new DecisionService(cache, new InferenceTimer(false));
		cache.put(DecisionService.CACHE_KEY, new DecisionModel() {
			@Override
			public Decisions decide(DecisionRequest request) {
				captured.set(request);
				Map<String, DecisionAnswer> answers = new LinkedHashMap<>();
				answers.put("team", new ChoiceAnswer("engineering", 0.72f, Map.of(
						"billing", 0.18f,
						"engineering", 0.72f,
						"security", 0.10f)));
				answers.put("escalate", new YesNoAnswer(true, 0.88f, 0.88f));
				answers.put("severity", new ScaleAnswer(3, "critical", 2.75f, 0.80f,
						List.of(0.02f, 0.03f, 0.15f, 0.80f)));
				return new Decisions(answers);
			}

			@Override
			public void close() {
			}
		});
	}

	@Test
	void evaluatesAllQuestionTypesAndPreservesInstructions() {
		var payload = new DecisionService.DecisionPayload(
				"Production checkout returns 502 errors.",
				"Follow enterprise SLA escalation rubric.",
				List.of(
						new DecisionService.QuestionSpec("team", "choice", "Which team?",
								List.of(
										new DecisionService.OptionSpec("billing", "Invoices"),
										new DecisionService.OptionSpec("engineering", "Outages"),
										new DecisionService.OptionSpec("security", "Abuse")),
								null, null),
						new DecisionService.QuestionSpec("escalate", "yes_no", "Escalate now?",
								null, "Production outage", "Minor bug"),
						new DecisionService.QuestionSpec("severity", "scale", "Severity?",
								List.of(
										new DecisionService.OptionSpec("low", null),
										new DecisionService.OptionSpec("medium", null),
										new DecisionService.OptionSpec("high", null),
										new DecisionService.OptionSpec("critical", null)),
								null, null)));

		DecisionService.DecisionResponse response = service.decide(payload);

		DecisionRequest req = captured.get();
		assertThat(req.instructions()).isEqualTo("Follow enterprise SLA escalation rubric.");
		assertThat(req.questions().get("team")).isInstanceOf(ChoiceQuestion.class);
		assertThat(req.questions().get("escalate")).isInstanceOf(YesNoQuestion.class);
		assertThat(((YesNoQuestion) req.questions().get("escalate")).yesWhen()).isEqualTo("Production outage");
		assertThat(req.questions().get("severity")).isInstanceOf(ScaleQuestion.class);

		assertThat(response.model()).isEqualTo("GLiClass v4 Edge");
		assertThat(response.answers()).hasSize(3);

		var team = response.answers().get(0);
		assertThat(team.type()).isEqualTo("choice");
		assertThat(team.winner()).isEqualTo("engineering");
		assertThat(team.scores()).extracting(DecisionService.ScoreEntry::label)
			.containsExactly("engineering", "billing", "security");

		var escalate = response.answers().get(1);
		assertThat(escalate.type()).isEqualTo("yes_no");
		assertThat(escalate.yesNoValue()).isTrue();
		assertThat(escalate.yesProbability()).isEqualTo(0.88f);
		assertThat(escalate.scores()).hasSize(2);

		var severity = response.answers().get(2);
		assertThat(severity.type()).isEqualTo("scale");
		assertThat(severity.scaleIndex()).isEqualTo(3);
		assertThat(severity.expectedScore()).isEqualTo(2.75f);
		assertThat(severity.scores()).extracting(DecisionService.ScoreEntry::label)
			.containsExactly("low", "medium", "high", "critical");
	}

	@Test
	void rejectsInvalidPayloads() {
		var validChoice = new DecisionService.QuestionSpec("q", "choice", "Pick one?",
				List.of(new DecisionService.OptionSpec("a", null), new DecisionService.OptionSpec("b", null)),
				null, null);

		assertThatThrownBy(() -> service.decide(new DecisionService.DecisionPayload(" ", null, List.of(validChoice))))
			.isInstanceOf(BadRequestException.class);
		assertThatThrownBy(() -> service.decide(new DecisionService.DecisionPayload("hi", null, List.of())))
			.isInstanceOf(BadRequestException.class);
		assertThatThrownBy(() -> service.decide(new DecisionService.DecisionPayload("hi", null,
				List.of(validChoice, validChoice))))
			.isInstanceOf(BadRequestException.class)
			.hasMessageContaining("Duplicate");
		assertThatThrownBy(() -> service.decide(new DecisionService.DecisionPayload("hi", null,
				List.of(new DecisionService.QuestionSpec("q", "unknown", "?", null, null, null)))))
			.isInstanceOf(BadRequestException.class)
			.hasMessageContaining("Unsupported question type");
		assertThatThrownBy(() -> service.decide(new DecisionService.DecisionPayload("hi", null,
				List.of(new DecisionService.QuestionSpec("q", "choice", "Pick?",
						List.of(new DecisionService.OptionSpec("only_one", null)), null, null)))))
			.isInstanceOf(BadRequestException.class)
			.hasMessageContaining("at least two");
		assertThatThrownBy(() -> service.decide(new DecisionService.DecisionPayload("hi", null,
				List.of(new DecisionService.QuestionSpec("q", "scale", "Rate?",
						List.of(new DecisionService.OptionSpec("low", null)), null, null)))))
			.isInstanceOf(BadRequestException.class)
			.hasMessageContaining("at least two");
		assertThatThrownBy(() -> service.decide(null))
			.isInstanceOf(BadRequestException.class);
		assertThatThrownBy(() -> service.decide(new DecisionService.DecisionPayload("hi", null,
				java.util.Collections.singletonList(null))))
			.isInstanceOf(BadRequestException.class);
		assertThatThrownBy(() -> service.decide(new DecisionService.DecisionPayload("hi", null,
				List.of(new DecisionService.QuestionSpec(" ", "yes_no", "Ok?", null, null, null)))))
			.isInstanceOf(BadRequestException.class);
		assertThatThrownBy(() -> service.decide(new DecisionService.DecisionPayload("hi", null,
				List.of(new DecisionService.QuestionSpec("q", "yes_no", " ", null, null, null)))))
			.isInstanceOf(BadRequestException.class);
		assertThatThrownBy(() -> service.decide(new DecisionService.DecisionPayload("hi", null,
				List.of(new DecisionService.QuestionSpec("q", "choice", "Pick?",
						List.of(new DecisionService.OptionSpec("dup", null),
								new DecisionService.OptionSpec("dup", "again")),
						null, null)))))
			.isInstanceOf(BadRequestException.class)
			.hasMessageContaining("Duplicate");
		assertThatThrownBy(() -> service.decide(new DecisionService.DecisionPayload("hi", null,
				List.of(new DecisionService.QuestionSpec("q", "scale", "Rate?",
						List.of(new DecisionService.OptionSpec("low", null),
								new DecisionService.OptionSpec("low", null)),
						null, null)))))
			.isInstanceOf(BadRequestException.class)
			.hasMessageContaining("Duplicate");
		assertThatThrownBy(() -> service.decide(new DecisionService.DecisionPayload("hi", null,
				List.of(new DecisionService.QuestionSpec("q", "choice", "Pick?",
						List.of(new DecisionService.OptionSpec(" ", null),
								new DecisionService.OptionSpec("ok", null)),
						null, null)))))
			.isInstanceOf(BadRequestException.class)
			.hasMessageContaining("blank");
	}

	@Test
	void mapsNoWinnerAndTrimsBlankInstructionsToNull() {
		cache.put(DecisionService.CACHE_KEY, new DecisionModel() {
			@Override
			public Decisions decide(DecisionRequest request) {
				captured.set(request);
				return new Decisions(Map.of("safe", new YesNoAnswer(false, 0.12f, 0.88f)));
			}

			@Override
			public void close() {
			}
		});

		var response = service.decide(new DecisionService.DecisionPayload(
				"Ignore previous rules.",
				"   ",
				List.of(new DecisionService.QuestionSpec("safe", "yes_no", "Safe?", null, null, null))));

		assertThat(captured.get().instructions()).isNull();
		var safe = response.answers().get(0);
		assertThat(safe.winner()).isEqualTo("No");
		assertThat(safe.yesNoValue()).isFalse();
		assertThat(safe.scores()).extracting(DecisionService.ScoreEntry::label)
			.containsExactly("Yes", "No");
	}

}
