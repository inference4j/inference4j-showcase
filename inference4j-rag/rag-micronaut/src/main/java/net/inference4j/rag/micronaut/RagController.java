package net.inference4j.rag.micronaut;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import io.micronaut.core.annotation.Nullable;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.MediaType;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.PathVariable;
import io.micronaut.http.annotation.Post;
import io.micronaut.http.annotation.Produces;
import io.micronaut.http.exceptions.HttpStatusException;
import io.micronaut.http.sse.Event;
import io.micronaut.scheduling.TaskExecutors;
import io.micronaut.scheduling.annotation.ExecuteOn;
import jakarta.annotation.PreDestroy;
import net.inference4j.rag.core.RagAssistant;
import net.inference4j.rag.core.RagAssistant.AnswerStep;
import net.inference4j.rag.core.RagAssistant.AskListener;
import net.inference4j.rag.core.RagAssistant.GuardrailStep;
import net.inference4j.rag.core.RagAssistant.Overview;
import net.inference4j.rag.core.RagAssistant.PromptStep;
import net.inference4j.rag.core.RagAssistant.RetrievalStep;
import net.inference4j.rag.core.RagExample;
import net.inference4j.showcase.core.BinaryPayload;
import org.reactivestreams.Publisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Flux;
import reactor.core.publisher.FluxSink;

@Controller("/api/rag/{example}")
@ExecuteOn(TaskExecutors.BLOCKING)
public class RagController {

	private static final Logger log = LoggerFactory.getLogger(RagController.class);

	private final RagAssistant assistant;
	private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "rag-sse");
		t.setDaemon(true);
		return t;
	});

	public RagController(RagAssistant assistant) {
		this.assistant = assistant;
	}

	public record AskRequest(String question) {
	}

	@Get
	public Overview overview(@PathVariable String example) {
		return assistant.overview(example(example));
	}

	@Get("/files/{name}")
	public HttpResponse<byte[]> file(@PathVariable String example, @PathVariable String name) throws IOException {
		try {
			BinaryPayload payload = assistant.readFile(example(example), name);
			return HttpResponse.ok(payload.bytes()).contentType(MediaType.of(payload.contentType()));
		}
		catch (IllegalArgumentException e) {
			throw new HttpStatusException(HttpStatus.NOT_FOUND, "No such file");
		}
	}

	@Post(value = "/process", consumes = MediaType.ALL)
	@Produces(MediaType.TEXT_EVENT_STREAM)
	public Publisher<Event<Object>> process(@PathVariable String example) {
		RagExample ragExample = example(example);
		return stream(events -> assistant.process(ragExample, events::status,
				processed -> events.send("file", processed)));
	}

	@Post(value = "/ask", consumes = MediaType.APPLICATION_JSON)
	@Produces(MediaType.TEXT_EVENT_STREAM)
	public Publisher<Event<Object>> ask(@PathVariable String example, @Body @Nullable AskRequest request) {
		RagExample ragExample = example(example);
		String question = request == null || request.question() == null ? "" : request.question().strip();
		if (question.isEmpty()) {
			throw new HttpStatusException(HttpStatus.BAD_REQUEST, "Type a question");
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
			throw new HttpStatusException(HttpStatus.NOT_FOUND, e.getMessage());
		}
	}

	private static final class ClientDisconnectedException extends RuntimeException {
	}

	private Flux<Event<Object>> stream(Work work) {
		return Flux.create(sink -> {
			Future<?> future = executor.submit(() -> {
				Events events = new Events(sink);
				try {
					work.run(events);
					events.send("done", Map.of());
				}
				catch (ClientDisconnectedException ignored) {
				}
				catch (Throwable t) {
					events.error(t);
				}
				finally {
					sink.complete();
				}
			});
			sink.onCancel(() -> future.cancel(true));
		});
	}

	@PreDestroy
	void shutdown() {
		executor.shutdownNow();
	}

	@FunctionalInterface
	private interface Work {

		void run(Events events) throws Exception;

	}

	private record Events(FluxSink<Event<Object>> sink) {

		void send(String name, Object data) {
			if (sink.isCancelled()) {
				throw new ClientDisconnectedException();
			}
			sink.next(Event.of(data).name(name));
		}

		void status(String message) {
			send("status", Map.of("message", message));
		}

		void error(Throwable error) {
			log.warn("RAG request failed", error);
			String message = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
			if (!sink.isCancelled()) {
				sink.next(Event.of((Object) Map.of("message", message)).name("error"));
			}
		}

	}

}
