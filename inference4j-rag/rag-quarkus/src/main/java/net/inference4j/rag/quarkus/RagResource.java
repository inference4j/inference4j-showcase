package net.inference4j.rag.quarkus;

import java.io.IOException;
import java.util.Map;

import io.smallrye.common.annotation.Blocking;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.infrastructure.Infrastructure;
import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.sse.OutboundSseEvent;
import jakarta.ws.rs.sse.Sse;
import net.inference4j.rag.core.RagAssistant;
import net.inference4j.rag.core.RagAssistant.AnswerStep;
import net.inference4j.rag.core.RagAssistant.AskListener;
import net.inference4j.rag.core.RagAssistant.GuardrailStep;
import net.inference4j.rag.core.RagAssistant.Overview;
import net.inference4j.rag.core.RagAssistant.PromptStep;
import net.inference4j.rag.core.RagAssistant.RetrievalStep;
import net.inference4j.rag.core.RagExample;
import net.inference4j.showcase.core.BinaryPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Path("/api/rag/{example}")
@Blocking
public class RagResource {

	private static final Logger log = LoggerFactory.getLogger(RagResource.class);

	@Inject RagAssistant assistant;
	@Inject Sse sse;

	public record AskRequest(String question) {
	}

	@GET
	@Produces(MediaType.APPLICATION_JSON)
	public Overview overview(@PathParam("example") String example) {
		return assistant.overview(example(example));
	}

	@GET
	@Path("/files/{name:.+}")
	public Response file(@PathParam("example") String example, @PathParam("name") String name) throws IOException {
		try {
			BinaryPayload payload = assistant.readFile(example(example), name);
			return Response.ok(payload.bytes()).type(payload.contentType()).build();
		}
		catch (IllegalArgumentException e) {
			throw new NotFoundException("No such file");
		}
	}

	@POST
	@Path("/process")
	@Produces(MediaType.SERVER_SENT_EVENTS)
	public Multi<OutboundSseEvent> process(@PathParam("example") String example) {
		RagExample ragExample = example(example);
		return stream(events -> assistant.process(ragExample,
				msg -> events.send("status", Map.of("message", msg)),
				processed -> events.send("file", processed)));
	}

	@POST
	@Path("/ask")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.SERVER_SENT_EVENTS)
	public Multi<OutboundSseEvent> ask(@PathParam("example") String example, AskRequest request) {
		RagExample ragExample = example(example);
		String question = request == null || request.question() == null ? "" : request.question().strip();
		if (question.isEmpty()) {
			throw new BadRequestException("Type a question");
		}
		return stream(events -> assistant.ask(ragExample, question, new AskListener() {
			@Override
			public void guardrail(GuardrailStep step) {
				events.send("guardrail", step);
			}

			@Override
			public void blocked() {
				events.send("blocked", Map.of());
			}

			@Override
			public void retrieval(RetrievalStep step) {
				events.send("retrieval", step);
			}

			@Override
			public void prompt(PromptStep step) {
				events.send("prompt", step);
			}

			@Override
			public void token(String token) {
				events.send("token", Map.of("text", token));
			}

			@Override
			public void answer(AnswerStep step) {
				events.send("answer", step);
			}
		}));
	}

	private static RagExample example(String id) {
		try {
			return RagExample.of(id);
		}
		catch (IllegalArgumentException e) {
			throw new NotFoundException(e.getMessage());
		}
	}

	private Multi<OutboundSseEvent> stream(Work work) {
		return Multi.createFrom().<OutboundSseEvent>emitter(emitter -> {
			Events events = (name, data) -> emitter.emit(sse.newEventBuilder()
				.name(name)
				.mediaType(MediaType.APPLICATION_JSON_TYPE)
				.data(data)
				.build());
			try {
				work.run(events);
				events.send("done", Map.of());
			}
			catch (Exception e) {
				log.warn("RAG request failed", e);
				String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
				events.send("error", Map.of("message", message));
			}
			finally {
				emitter.complete();
			}
		}).runSubscriptionOn(Infrastructure.getDefaultWorkerPool());
	}

	@FunctionalInterface
	private interface Work {

		void run(Events events) throws Exception;

	}

	@FunctionalInterface
	private interface Events {

		void send(String name, Object data);

	}

}
