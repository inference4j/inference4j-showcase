package net.inference4j.showcase.quarkus;

import java.util.Map;
import java.util.function.Consumer;

import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.infrastructure.Infrastructure;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.sse.OutboundSseEvent;
import jakarta.ws.rs.sse.Sse;

final class SseSupport {

	private SseSupport() {
	}

	@FunctionalInterface
	interface StreamingWork {

		void run(Consumer<Event> send) throws Exception;

	}

	record Event(String name, Object data) {
	}

	static Multi<OutboundSseEvent> stream(Sse sse, StreamingWork work) {
		return Multi.createFrom().<OutboundSseEvent>emitter(emitter -> {
			try {
				work.run(event -> emitter.emit(sse.newEventBuilder()
					.name(event.name())
					.mediaType(MediaType.APPLICATION_JSON_TYPE)
					.data(event.data())
					.build()));
				emitter.complete();
			}
			catch (Exception e) {
				emitter.emit(sse.newEventBuilder()
					.name("error")
					.mediaType(MediaType.APPLICATION_JSON_TYPE)
					.data(Map.of("message", String.valueOf(e.getMessage())))
					.build());
				emitter.complete();
			}
		}).runSubscriptionOn(Infrastructure.getDefaultWorkerPool());
	}

}
