package net.inference4j.rag.tck;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Shared black-box contract suite executed against {@code rag-boot}, {@code rag-quarkus}, and {@code rag-micronaut}. */
public abstract class RagContractTestSuite {

	protected final HttpClient http = HttpClient.newBuilder()
		.connectTimeout(Duration.ofSeconds(5))
		.build();

	protected abstract URI baseUri();

	@Test
	void servesSharedRagStaticAssetsAndShowcaseCss() throws Exception {
		HttpResponse<String> index = get("/");
		assertThat(index.statusCode()).isEqualTo(200);
		assertThat(index.body()).contains("inference4j RAG");
		assertThat(get("/css/style.css").statusCode()).isEqualTo(200);
		assertThat(get("/css/rag.css").statusCode()).isEqualTo(200);
		assertThat(get("/js/rag.js").statusCode()).isEqualTo(200);
	}

	@Test
	void describesCallsExample() throws Exception {
		HttpResponse<String> res = get("/api/rag/calls");
		assertThat(res.statusCode()).isEqualTo(200);
		assertThat(res.body()).contains("\"example\":\"calls\"").contains("\"guarded\":false")
			.contains("call-2026-10-29.wav");
	}

	@Test
	void servesExampleMediaFile() throws Exception {
		HttpResponse<byte[]> res = http.send(HttpRequest.newBuilder(uri("/api/rag/calls/files/call-2026-10-29.wav"))
			.GET().build(), HttpResponse.BodyHandlers.ofByteArray());
		assertThat(res.statusCode()).isEqualTo(200);
		assertThat(res.headers().firstValue("Content-Type").orElse("")).startsWith("audio/wav");
		assertThat(res.body()).startsWith('R', 'I', 'F', 'F');
	}

	@Test
	void rejectsUnknownExampleAndFileWith404() throws Exception {
		assertThat(get("/api/rag/emails").statusCode()).isEqualTo(404);
		assertThat(post("/api/rag/emails/process", "{}").statusCode()).isEqualTo(404);
		assertThat(get("/api/rag/paperwork/files/secrets.txt").statusCode()).isEqualTo(404);
	}

	@Test
	void rejectsBlankQuestionWith400() throws Exception {
		assertThat(post("/api/rag/paperwork/ask", "{}").statusCode()).isEqualTo(400);
		assertThat(post("/api/rag/paperwork/ask", "{\"question\":\"  \"}").statusCode()).isEqualTo(400);
	}

	private URI uri(String path) {
		String base = baseUri().toString();
		if (base.endsWith("/")) {
			base = base.substring(0, base.length() - 1);
		}
		return URI.create(base + path);
	}

	private HttpResponse<String> get(String path) throws Exception {
		return http.send(HttpRequest.newBuilder(uri(path)).GET().build(),
				HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
	}

	private HttpResponse<String> post(String path, String body) throws Exception {
		return http.send(HttpRequest.newBuilder(uri(path))
			.header("Content-Type", "application/json")
			.POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
			.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
	}

}
