package net.inference4j.showcase.micronaut;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import io.micronaut.context.annotation.Property;
import io.micronaut.context.annotation.Replaces;
import io.micronaut.context.annotation.Requires;
import io.micronaut.runtime.server.EmbeddedServer;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Smoke tests verifying Micronaut management/dashboard routes and binary+text WebSocket frame dispatch. */
@MicronautTest
@Property(name = "spec.name", value = "MicronautSmokeTests")
@Property(name = "micronaut.server.port", value = "-1")
@Property(name = "inference4j.dashboard.enabled", value = "true")
class MicronautSmokeTests {

	@Inject
	EmbeddedServer server;

	@Inject
	StubLiveSessionBridge liveService;

	private final HttpClient http = HttpClient.newBuilder()
		.connectTimeout(Duration.ofSeconds(5))
		.build();

	@Test
	void servesManagementEndpointsAndDashboardWithJacksonDatabind() throws Exception {
		HttpResponse<String> health = get("/health");
		assertThat(health.statusCode()).isEqualTo(200);
		assertThat(health.body()).contains("\"status\"");

		HttpResponse<String> models = get("/models");
		assertThat(models.statusCode()).isEqualTo(200);
		assertThat(models.body()).contains("\"models\"");

		HttpResponse<String> dashboard = get("/inference4j/");
		assertThat(dashboard.statusCode()).isEqualTo(200);
		assertThat(dashboard.body()).contains("<html");

		HttpResponse<String> info = get("/inference4j/api/info");
		assertThat(info.statusCode()).isEqualTo(200);
		assertThat(info.body()).contains("\"readOnly\":false");

		HttpResponse<String> cache = get("/inference4j/api/cache");
		assertThat(cache.statusCode()).isEqualTo(200);
		assertThat(cache.body()).contains("\"");
	}

	@Test
	void dispatchesBothLargeBinaryAndTextFramesOverWebSocket() throws Exception {
		liveService.reset();
		int largeFrameSize = 128 * 1024;
		URI wsUri = URI.create(server.getURI().toString().replaceFirst("^http", "ws")
				+ "/ws/audio/live-transcription?model=small&sampleRate=16000");
		CompletableFuture<Void> closed = new CompletableFuture<>();
		WebSocket ws = http.newWebSocketBuilder()
			.buildAsync(wsUri, new WebSocket.Listener() {
				@Override
				public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
					closed.complete(null);
					return null;
				}
			})
			.get(5, TimeUnit.SECONDS);

		ws.sendBinary(ByteBuffer.allocate(largeFrameSize), true).get(5, TimeUnit.SECONDS);
		ws.sendText("stop", true).get(5, TimeUnit.SECONDS);
		assertThat(liveService.binaryBytes.get(5, TimeUnit.SECONDS)).isEqualTo(largeFrameSize);
		assertThat(liveService.textMessage.get(5, TimeUnit.SECONDS)).isEqualTo("stop");

		ws.sendClose(WebSocket.NORMAL_CLOSURE, "done").get(5, TimeUnit.SECONDS);
		closed.get(5, TimeUnit.SECONDS);
		liveService.closedOnServer.get(5, TimeUnit.SECONDS);
	}

	private HttpResponse<String> get(String path) throws Exception {
		String base = server.getURI().toString();
		if (base.endsWith("/")) {
			base = base.substring(0, base.length() - 1);
		}
		return http.send(HttpRequest.newBuilder(URI.create(base + path)).GET().build(),
				HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
	}

	@Singleton
	@Replaces(LiveSessionBridge.class)
	@Requires(property = "spec.name", value = "MicronautSmokeTests")
	static class StubLiveSessionBridge implements LiveSessionBridge {

		volatile CompletableFuture<Integer> binaryBytes = new CompletableFuture<>();
		volatile CompletableFuture<String> textMessage = new CompletableFuture<>();
		volatile CompletableFuture<Void> closedOnServer = new CompletableFuture<>();

		void reset() {
			binaryBytes = new CompletableFuture<>();
			textMessage = new CompletableFuture<>();
			closedOnServer = new CompletableFuture<>();
		}

		@Override
		public Handle open(String model, int sampleRate, Consumer<String> sendJson) {
			return new Handle() {
				@Override
				public void handleAudio(ByteBuffer pcm) {
					binaryBytes.complete(pcm.remaining());
				}

				@Override
				public void handleText(String text) {
					textMessage.complete(text);
				}

				@Override
				public void close() {
					closedOnServer.complete(null);
				}
			};
		}

	}

}
