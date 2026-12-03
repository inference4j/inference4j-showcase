package net.inference4j.rag;

import java.util.List;

import net.inference4j.rag.RagAssistant.Overview;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** The RAG endpoints with a stand-in assistant: no model is downloaded. */
@WebMvcTest(RagController.class)
class RagControllerTests {

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private RagAssistant assistant;

	@Test
	void describesAnExample() {
		when(assistant.overview(RagExample.CALLS))
			.thenReturn(new Overview("calls", RagExample.CALLS.files, List.of(), false));

		assertThat(mvc.get().uri("/api/rag/calls"))
			.hasStatusOk()
			.bodyJson()
			.isLenientlyEqualTo("""
					{
					  "example": "calls",
					  "guarded": false,
					  "processed": [],
					  "files": [
					    {"name": "call-2026-10-29.wav", "label": "Phone call on 29 October 2026", "shortLabel": "29 Oct call"},
					    {"name": "call-2026-11-02.wav"},
					    {"name": "call-2026-11-04.wav"}
					  ]
					}""");
	}

	@Test
	void rejectsAnUnknownExample() {
		assertThat(mvc.get().uri("/api/rag/emails")).hasStatus(404);
		assertThat(mvc.post().uri("/api/rag/emails/process")).hasStatus(404);
		verifyNoInteractions(assistant);
	}

	@Test
	void rejectsAnEmptyQuestion() {
		for (String body : List.of("{}", """
				{"question": "  "}""")) {
			assertThat(mvc.post().uri("/api/rag/paperwork/ask").contentType(MediaType.APPLICATION_JSON).content(body))
				.hasStatus(400);
		}
		verifyNoInteractions(assistant);
	}

	@Test
	void rejectsAnUnknownFile() {
		when(assistant.file(eq(RagExample.PAPERWORK), any()))
			.thenThrow(new IllegalArgumentException("Unknown file: secrets.txt"));

		assertThat(mvc.get().uri("/api/rag/paperwork/files/secrets.txt")).hasStatus(404);
	}

}
