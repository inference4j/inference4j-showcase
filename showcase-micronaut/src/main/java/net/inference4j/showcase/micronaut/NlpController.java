package net.inference4j.showcase.micronaut;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;

import io.github.inference4j.nlp.TextClassification;
import io.micronaut.http.MediaType;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Post;
import io.micronaut.http.annotation.Produces;
import io.micronaut.http.sse.Event;
import io.micronaut.scheduling.TaskExecutors;
import io.micronaut.scheduling.annotation.ExecuteOn;
import jakarta.inject.Named;
import net.inference4j.showcase.core.nlp.DecisionService;
import net.inference4j.showcase.core.nlp.Gpt2Service;
import net.inference4j.showcase.core.nlp.GrammarService;
import net.inference4j.showcase.core.nlp.NerService;
import net.inference4j.showcase.core.nlp.PiiService;
import net.inference4j.showcase.core.nlp.PromptInjectionService;
import net.inference4j.showcase.core.nlp.RerankService;
import net.inference4j.showcase.core.nlp.SentimentService;
import net.inference4j.showcase.core.nlp.SummarizationService;
import net.inference4j.showcase.core.nlp.Text2SqlService;
import net.inference4j.showcase.core.nlp.TranslationService;
import net.inference4j.showcase.core.nlp.ZeroShotService;
import org.reactivestreams.Publisher;

@Controller("/api/nlp")
@ExecuteOn(TaskExecutors.BLOCKING)
@ServerTiming
public class NlpController {

	private final SentimentService sentiment;
	private final GrammarService grammar;
	private final PromptInjectionService promptInjection;
	private final NerService ner;
	private final PiiService pii;
	private final ZeroShotService zeroShot;
	private final DecisionService decision;
	private final RerankService rerank;
	private final Gpt2Service gpt2;
	private final SummarizationService summarization;
	private final TranslationService translation;
	private final Text2SqlService text2Sql;
	private final ExecutorService executor;

	public NlpController(SentimentService sentiment, GrammarService grammar, PromptInjectionService promptInjection,
			NerService ner, PiiService pii, ZeroShotService zeroShot, DecisionService decision, RerankService rerank,
			Gpt2Service gpt2, SummarizationService summarization, TranslationService translation,
			Text2SqlService text2Sql, @Named("showcase-sse") ExecutorService executor) {
		this.sentiment = sentiment;
		this.grammar = grammar;
		this.promptInjection = promptInjection;
		this.ner = ner;
		this.pii = pii;
		this.zeroShot = zeroShot;
		this.decision = decision;
		this.rerank = rerank;
		this.gpt2 = gpt2;
		this.summarization = summarization;
		this.translation = translation;
		this.text2Sql = text2Sql;
		this.executor = executor;
	}

	@Post(value = "/sentiment", consumes = MediaType.TEXT_PLAIN)
	public List<TextClassification> sentiment(@Body String text) {
		return sentiment.analyze(text);
	}

	@Post(value = "/grammar", consumes = MediaType.TEXT_PLAIN)
	public GrammarService.CorrectionResult grammar(@Body String text) {
		return grammar.correct(text);
	}

	@Post(value = "/prompt-injection", consumes = MediaType.TEXT_PLAIN)
	public PromptInjectionService.InjectionResponse promptInjection(@Body String text) {
		return promptInjection.check(text);
	}

	@Post("/ner")
	public NerService.NerResponse ner(@Body NerService.NerRequest request) {
		return ner.recognize(request);
	}

	@Post("/pii")
	public PiiService.PiiResponse pii(@Body PiiService.PiiRequest request) {
		return pii.detect(request);
	}

	@Post("/zero-shot")
	public ZeroShotService.ZeroShotResponse zeroShot(@Body ZeroShotService.ZeroShotRequest request) {
		return zeroShot.classify(request);
	}

	@Post("/decision")
	public DecisionService.DecisionResponse decision(@Body DecisionService.DecisionPayload request) {
		return decision.decide(request);
	}

	@Post("/rerank")
	public RerankService.RerankResponse rerank(@Body RerankService.RerankRequest request) {
		return rerank.rerank(request);
	}

	@Post(value = "/gpt2")
	@Produces(MediaType.TEXT_EVENT_STREAM)
	public Publisher<Event<Object>> gpt2(@Body Gpt2Service.GenerateRequest request) {
		gpt2.validateModel(request);
		return SseSupport.stream(executor, send -> gpt2.generate(request,
				token -> send.accept(new SseSupport.SseEvent("token", token)),
				done -> send.accept(new SseSupport.SseEvent("done", done))));
	}

	@Post(value = "/summarization")
	@Produces(MediaType.TEXT_EVENT_STREAM)
	public Publisher<Event<Object>> summarize(@Body SummarizationService.SummarizeRequest request) {
		summarization.validateModel(request);
		return SseSupport.stream(executor, send -> summarization.summarize(request,
				token -> send.accept(new SseSupport.SseEvent("token", token)),
				done -> send.accept(new SseSupport.SseEvent("done", done))));
	}

	@Post(value = "/translation")
	@Produces(MediaType.TEXT_EVENT_STREAM)
	public Publisher<Event<Object>> translate(@Body TranslationService.TranslateRequest request) {
		translation.validateTarget(request);
		return SseSupport.stream(executor, send -> translation.translate(request,
				token -> send.accept(new SseSupport.SseEvent("token", token)),
				done -> send.accept(new SseSupport.SseEvent("done", done))));
	}

	@Post(value = "/text2sql")
	@Produces(MediaType.TEXT_EVENT_STREAM)
	public Publisher<Event<Object>> text2sql(@Body Text2SqlService.GenerateRequest request) {
		text2Sql.validateModel(request);
		return SseSupport.stream(executor, send -> text2Sql.generate(request,
				token -> send.accept(new SseSupport.SseEvent("token", token)),
				done -> send.accept(new SseSupport.SseEvent("done", done))));
	}

	@Post("/text2sql/execute")
	public List<Map<String, Object>> executeSql(@Body Text2SqlService.ExecuteRequest request) {
		return text2Sql.execute(request);
	}

}
