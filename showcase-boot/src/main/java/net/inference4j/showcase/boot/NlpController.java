package net.inference4j.showcase.boot;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;

import io.github.inference4j.nlp.TextClassification;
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
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/nlp")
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
			Text2SqlService text2Sql, ExecutorService executor) {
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

	@PostMapping(value = "/sentiment", consumes = MediaType.TEXT_PLAIN_VALUE)
	public List<TextClassification> sentiment(@RequestBody String text) {
		return sentiment.analyze(text);
	}

	@PostMapping(value = "/grammar", consumes = MediaType.TEXT_PLAIN_VALUE)
	public GrammarService.CorrectionResult grammar(@RequestBody String text) {
		return grammar.correct(text);
	}

	@PostMapping(value = "/prompt-injection", consumes = MediaType.TEXT_PLAIN_VALUE)
	public PromptInjectionService.InjectionResponse promptInjection(@RequestBody String text) {
		return promptInjection.check(text);
	}

	@PostMapping("/ner")
	public NerService.NerResponse ner(@RequestBody NerService.NerRequest request) {
		return ner.recognize(request);
	}

	@PostMapping("/pii")
	public PiiService.PiiResponse pii(@RequestBody PiiService.PiiRequest request) {
		return pii.detect(request);
	}

	@PostMapping("/zero-shot")
	public ZeroShotService.ZeroShotResponse zeroShot(@RequestBody ZeroShotService.ZeroShotRequest request) {
		return zeroShot.classify(request);
	}

	@PostMapping("/decision")
	public DecisionService.DecisionResponse decision(@RequestBody DecisionService.DecisionPayload request) {
		return decision.decide(request);
	}

	@PostMapping("/rerank")
	public RerankService.RerankResponse rerank(@RequestBody RerankService.RerankRequest request) {
		return rerank.rerank(request);
	}

	@PostMapping(value = "/gpt2", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter gpt2(@RequestBody Gpt2Service.GenerateRequest request) {
		gpt2.validateModel(request);
		return SseSupport.stream(executor, send -> gpt2.generate(request,
				token -> send.accept(new SseSupport.Event("token", token)),
				done -> send.accept(new SseSupport.Event("done", done))));
	}

	@PostMapping(value = "/summarization", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter summarize(@RequestBody SummarizationService.SummarizeRequest request) {
		summarization.validateModel(request);
		return SseSupport.stream(executor, send -> summarization.summarize(request,
				token -> send.accept(new SseSupport.Event("token", token)),
				done -> send.accept(new SseSupport.Event("done", done))));
	}

	@PostMapping(value = "/translation", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter translate(@RequestBody TranslationService.TranslateRequest request) {
		translation.validateTarget(request);
		return SseSupport.stream(executor, send -> translation.translate(request,
				token -> send.accept(new SseSupport.Event("token", token)),
				done -> send.accept(new SseSupport.Event("done", done))));
	}

	@PostMapping(value = "/text2sql", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter text2sql(@RequestBody Text2SqlService.GenerateRequest request) {
		text2Sql.validateModel(request);
		return SseSupport.stream(executor, send -> text2Sql.generate(request,
				token -> send.accept(new SseSupport.Event("token", token)),
				done -> send.accept(new SseSupport.Event("done", done))));
	}

	@PostMapping("/text2sql/execute")
	public List<Map<String, Object>> executeSql(@RequestBody Text2SqlService.ExecuteRequest request) {
		return text2Sql.execute(request);
	}

}
