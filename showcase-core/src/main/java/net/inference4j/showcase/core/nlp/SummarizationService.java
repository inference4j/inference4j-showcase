package net.inference4j.showcase.core.nlp;

import java.util.Set;
import java.util.function.Consumer;

import io.github.inference4j.generation.GenerationResult;
import io.github.inference4j.nlp.BartSummarizer;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;
import net.inference4j.showcase.core.ShowcaseErrors.TokenEvent;

public class SummarizationService {

	private static final Set<String> KNOWN_MODELS = Set.of("distilbart-cnn", "bart-large-cnn");

	public record SummarizeRequest(String text, String model) {
	}

	public record DoneEvent(int tokenCount, long durationMillis) {
	}

	private final LoadedModelCache cache;
	private final InferenceTimer timer;

	public SummarizationService(LoadedModelCache cache, InferenceTimer timer) {
		this.cache = cache;
		this.timer = timer;
	}

	public String validateModel(SummarizeRequest request) {
		String model = request != null && request.model() != null ? request.model() : "distilbart-cnn";
		if (!KNOWN_MODELS.contains(model)) {
			throw new BadRequestException("Unknown model: " + model);
		}
		return model;
	}

	public void summarize(SummarizeRequest request, Consumer<TokenEvent> onToken, Consumer<DoneEvent> onDone) {
		String model = validateModel(request);
		BartSummarizer summarizer = cache.get(model, () -> buildSummarizer(model));
		InferenceTimer.Stream timing = timer.stream("summarization", model, "tokens");
		GenerationResult result = summarizer.summarize(request.text(),
				timing.wrap(token -> onToken.accept(new TokenEvent(token))));
		timing.done(result.generatedTokens());
		onDone.accept(new DoneEvent(result.generatedTokens(), result.duration().toMillis()));
	}

	private BartSummarizer buildSummarizer(String model) {
		BartSummarizer.Builder builder = switch (model) {
			case "bart-large-cnn" -> BartSummarizer.bartLargeCnn();
			default -> BartSummarizer.distilBartCnn();
		};
		return builder.modelSource(cache.modelSource()).maxNewTokens(150).build();
	}

}
