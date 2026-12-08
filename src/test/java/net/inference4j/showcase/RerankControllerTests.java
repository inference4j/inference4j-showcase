package net.inference4j.showcase;

import java.util.List;
import java.util.Map;

import io.github.inference4j.nlp.QueryDocumentPair;
import io.github.inference4j.nlp.SearchReranker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** The reranking endpoint with stand-in rerankers: no model is downloaded. */
@WebMvcTest(RerankController.class)
@Import(InferenceTimer.class)
class RerankControllerTests {

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private ModelCache cache;

	@BeforeEach
	void cachedRerankers() {
		// MiniLM prefers documents about cats, bge documents about dogs: they disagree on the top result
		when(cache.get(eq("rerank-minilm"), any())).thenReturn(new FakeReranker(Map.of("cat", 0.9f, "dog", 0.4f)));
		when(cache.get(eq("rerank-bge-int8"), any())).thenReturn(new FakeReranker(Map.of("cat", 0.3f, "dog", 0.8f)));
		when(cache.get(eq("rerank-bge-fp16-stride"), any())).thenReturn(new FakeReranker(Map.of("dog", 0.7f)));
	}

	@Test
	void ranksDocumentsWithBothModels() {
		assertThat(mvc.post()
			.uri("/api/nlp/rerank")
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"query": "pets", "documents": ["the weather", "a dog", "a cat"], "models": ["bge", "minilm"]}"""))
			.hasStatusOk()
			.bodyJson()
			.isLenientlyEqualTo("""
					{
					  "stride": false,
					  "results": [
					    {"model": "minilm", "name": "MiniLM-L6 (MS MARCO)", "ranking": [
					      {"index": 2, "rank": 1, "score": 0.9, "document": "a cat"},
					      {"index": 1, "rank": 2, "score": 0.4, "document": "a dog"},
					      {"index": 0, "rank": 3, "score": 0.0, "document": "the weather"}
					    ]},
					    {"model": "bge", "name": "bge-reranker-v2-m3 (int8)", "ranking": [
					      {"index": 1, "rank": 1, "score": 0.8},
					      {"index": 2, "rank": 2, "score": 0.3},
					      {"index": 0, "rank": 3, "score": 0.0}
					    ]}
					  ]
					}""");
	}

	@Test
	void usesTheChosenPrecisionAndStride() {
		assertThat(mvc.post()
			.uri("/api/nlp/rerank")
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"query": "pets", "documents": ["a cat", " ", "a dog"], "models": ["bge"],
					 "precision": "fp16", "stride": true}"""))
			.hasStatusOk()
			.bodyJson()
			.isLenientlyEqualTo("""
					{
					  "stride": true,
					  "results": [
					    {"model": "bge", "name": "bge-reranker-v2-m3 (fp16)", "ranking": [
					      {"index": 1, "rank": 1, "document": "a dog"},
					      {"index": 0, "rank": 2, "document": "a cat"}
					    ]}
					  ]
					}""");
		verify(cache, never()).get(eq("rerank-minilm"), any());
	}

	@Test
	void keepsInputOrderForEqualScores() {
		assertThat(RerankController.rank(List.of("a", "b", "c"), new float[] { 0.1f, 0.5f, 0.1f }))
			.extracting(RerankController.RankedDocument::index)
			.containsExactly(1, 0, 2);
	}

	@Test
	void rejectsBadRequestsBeforeLoadingAModel() {
		String longDocument = "a".repeat(RerankController.MAX_DOCUMENT_LENGTH + 1);
		String tooManyDocuments = "\"d\",".repeat(RerankController.MAX_DOCUMENTS) + "\"d\"";
		String tooMuchText = ("\"" + "a".repeat(RerankController.MAX_DOCUMENT_LENGTH) + "\",").repeat(3) + "\"a\"";
		for (String body : List.of("""
				{"query": " ", "documents": ["a"]}""", """
				{"query": "q", "documents": []}""", """
				{"query": "q", "documents": [" "]}""", """
				{"query": "q", "documents": [%s]}""".formatted(tooManyDocuments), """
				{"query": "q", "documents": ["%s"]}""".formatted(longDocument), """
				{"query": "q", "documents": [%s]}""".formatted(tooMuchText), """
				{"query": "%s", "documents": ["a"]}""".formatted("q".repeat(RerankController.MAX_QUERY_LENGTH + 1)), """
				{"query": "q", "documents": ["a"], "models": ["colbert"]}""", """
				{"query": "q", "documents": ["a"], "precision": "int4"}""")) {
			assertThat(mvc.post().uri("/api/nlp/rerank").contentType(MediaType.APPLICATION_JSON).content(body))
				.hasStatus(400);
		}
		verifyNoInteractions(cache);
	}

	@Test
	void reportsEachInferenceCallInServerTiming() {
		var result = mvc.post()
			.uri("/api/nlp/rerank")
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"query": "pets", "documents": ["a dog", "a cat"], "models": ["bge", "minilm"]}""")
			.exchange();

		assertThat(result).hasStatusOk();
		assertThat(result.getResponse().getHeader("Server-Timing"))
			.matches("rerank;dur=\\d+\\.\\d;desc=\"rerank-minilm\", rerank;dur=\\d+\\.\\d;desc=\"rerank-bge-int8\"");
	}

	/** Scores a document by the first keyword it contains, 0 when none. */
	private record FakeReranker(Map<String, Float> keywords) implements SearchReranker {

		@Override
		public Float run(QueryDocumentPair input) {
			return keywords.entrySet()
				.stream()
				.filter(k -> input.document().contains(k.getKey()))
				.map(Map.Entry::getValue)
				.findFirst()
				.orElse(0f);
		}

		@Override
		public void close() {
		}

	}

}
