package net.inference4j.showcase.micronaut;

import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.function.Consumer;

import io.micronaut.http.sse.Event;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Flux;

final class SseSupport {

	private static final Logger log = LoggerFactory.getLogger(SseSupport.class);

	private SseSupport() {
	}

	@FunctionalInterface
	interface StreamingWork {

		void run(Consumer<SseEvent> send) throws Exception;

	}

	record SseEvent(String name, Object data) {
	}

	private static final class ClientDisconnectedException extends RuntimeException {
	}

	static Flux<Event<Object>> stream(ExecutorService executor, StreamingWork work) {
		return Flux.create(sink -> {
			Future<?> future = executor.submit(() -> {
				try {
					work.run(event -> {
						if (sink.isCancelled()) {
							throw new ClientDisconnectedException();
						}
						sink.next(Event.of(event.data()).name(event.name()));
					});
				}
				catch (ClientDisconnectedException ignored) {
				}
				catch (Throwable t) {
					log.warn("SSE stream failed", t);
					if (!sink.isCancelled()) {
						String message = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
						sink.next(Event.of((Object) Map.of("message", message)).name("error"));
					}
				}
				finally {
					sink.complete();
				}
			});
			sink.onCancel(() -> future.cancel(true));
		});
	}

}
