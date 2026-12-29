package net.inference4j.showcase.quarkus;

import java.util.List;
import java.util.Map;

import io.github.inference4j.nlp.TextClassification;
import io.smallrye.common.annotation.Blocking;
import io.smallrye.mutiny.Multi;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.sse.OutboundSseEvent;
import jakarta.ws.rs.sse.Sse;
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

@Path("/api/nlp")
@Blocking
public class NlpResource {

	@Inject SentimentService sentiment;
	@Inject GrammarService grammar;
	@Inject PromptInjectionService promptInjection;
	@Inject NerService ner;
	@Inject PiiService pii;
	@Inject ZeroShotService zeroShot;
	@Inject DecisionService decision;
	@Inject RerankService rerank;
	@Inject Gpt2Service gpt2;
	@Inject SummarizationService summarization;
	@Inject TranslationService translation;
	@Inject Text2SqlService text2Sql;
	@Inject Sse sse;

	@POST
	@Path("/sentiment")
	@Consumes(MediaType.TEXT_PLAIN)
	@Produces(MediaType.APPLICATION_JSON)
	public List<TextClassification> sentiment(String text) {
		return sentiment.analyze(text);
	}

	@POST
	@Path("/grammar")
	@Consumes(MediaType.TEXT_PLAIN)
	@Produces(MediaType.APPLICATION_JSON)
	public GrammarService.CorrectionResult grammar(String text) {
		return grammar.correct(text);
	}

	@POST
	@Path("/prompt-injection")
	@Consumes(MediaType.TEXT_PLAIN)
	@Produces(MediaType.APPLICATION_JSON)
	public PromptInjectionService.InjectionResponse promptInjection(String text) {
		return promptInjection.check(text);
	}

	@POST
	@Path("/ner")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.APPLICATION_JSON)
	public NerService.NerResponse ner(NerService.NerRequest request) {
		return ner.recognize(request);
	}

	@POST
	@Path("/pii")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.APPLICATION_JSON)
	public PiiService.PiiResponse pii(PiiService.PiiRequest request) {
		return pii.detect(request);
	}

	@POST
	@Path("/zero-shot")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.APPLICATION_JSON)
	public ZeroShotService.ZeroShotResponse zeroShot(ZeroShotService.ZeroShotRequest request) {
		return zeroShot.classify(request);
	}

	@POST
	@Path("/decision")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.APPLICATION_JSON)
	public DecisionService.DecisionResponse decision(DecisionService.DecisionPayload request) {
		return decision.decide(request);
	}

	@POST
	@Path("/rerank")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.APPLICATION_JSON)
	public RerankService.RerankResponse rerank(RerankService.RerankRequest request) {
		return rerank.rerank(request);
	}

	@POST
	@Path("/gpt2")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.SERVER_SENT_EVENTS)
	public Multi<OutboundSseEvent> gpt2(Gpt2Service.GenerateRequest request) {
		gpt2.validateModel(request);
		return SseSupport.stream(sse, send -> gpt2.generate(request,
				token -> send.accept(new SseSupport.Event("token", token)),
				done -> send.accept(new SseSupport.Event("done", done))));
	}

	@POST
	@Path("/summarization")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.SERVER_SENT_EVENTS)
	public Multi<OutboundSseEvent> summarize(SummarizationService.SummarizeRequest request) {
		summarization.validateModel(request);
		return SseSupport.stream(sse, send -> summarization.summarize(request,
				token -> send.accept(new SseSupport.Event("token", token)),
				done -> send.accept(new SseSupport.Event("done", done))));
	}

	@POST
	@Path("/translation")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.SERVER_SENT_EVENTS)
	public Multi<OutboundSseEvent> translate(TranslationService.TranslateRequest request) {
		translation.validateTarget(request);
		return SseSupport.stream(sse, send -> translation.translate(request,
				token -> send.accept(new SseSupport.Event("token", token)),
				done -> send.accept(new SseSupport.Event("done", done))));
	}

	@POST
	@Path("/text2sql")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.SERVER_SENT_EVENTS)
	public Multi<OutboundSseEvent> text2sql(Text2SqlService.GenerateRequest request) {
		text2Sql.validateModel(request);
		return SseSupport.stream(sse, send -> text2Sql.generate(request,
				token -> send.accept(new SseSupport.Event("token", token)),
				done -> send.accept(new SseSupport.Event("done", done))));
	}

	@POST
	@Path("/text2sql/execute")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.APPLICATION_JSON)
	public List<Map<String, Object>> executeSql(Text2SqlService.ExecuteRequest request) {
		return text2Sql.execute(request);
	}

}
