package net.inference4j.showcase.boot;

import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

final class SseSupport {

	private SseSupport() {
	}

	@FunctionalInterface
	interface StreamingWork {

		void run(Consumer<Event> send) throws Exception;

	}

	record Event(String name, Object data) {
	}

	static SseEmitter stream(ExecutorService executor, StreamingWork work) {
		SseEmitter emitter = new SseEmitter(300_000L);
		executor.submit(() -> {
			try {
				work.run(event -> sendJson(emitter, event.name(), event.data()));
				emitter.complete();
			}
			catch (Exception e) {
				try {
					sendJson(emitter, "error", Map.of("message", String.valueOf(e.getMessage())));
				}
				catch (Exception ignored) {
				}
				emitter.completeWithError(e);
			}
		});
		return emitter;
	}

	private static void sendJson(SseEmitter emitter, String name, Object data) {
		try {
			emitter.send(SseEmitter.event().name(name).data(data, MediaType.APPLICATION_JSON));
		}
		catch (Exception e) {
			throw new RuntimeException(e);
		}
	}

}
