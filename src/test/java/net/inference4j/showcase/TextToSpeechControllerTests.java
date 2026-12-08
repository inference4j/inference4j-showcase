package net.inference4j.showcase;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import io.github.inference4j.audio.SpeechChunk;
import io.github.inference4j.audio.SpeechOptions;
import io.github.inference4j.audio.SpeechSynthesizer;
import io.github.inference4j.audio.Voice;
import io.github.inference4j.preprocessing.audio.AudioData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** The text-to-speech endpoints with a stand-in synthesizer: no model is downloaded. */
@WebMvcTest(TextToSpeechController.class)
@Import(InferenceTimer.class)
class TextToSpeechControllerTests {

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private ModelCache cache;

	@BeforeEach
	void cachedSynthesizer() {
		when(cache.get(eq("tts-kokoro"), any())).thenReturn(new FakeSynthesizer());
	}

	@Test
	void listsVoicesWithTheirAccent() {
		assertThat(mvc.get().uri("/api/audio/text-to-speech/voices?model=kokoro"))
			.hasStatusOk()
			.bodyJson()
			.isLenientlyEqualTo("""
					{
					  "model": "kokoro",
					  "defaultVoice": "af_heart",
					  "voices": [
					    {"id": "af_heart", "name": "Heart", "description": "Female", "accent": "American"},
					    {"id": "bf_emma", "name": "Emma", "description": "Female", "accent": "British"}
					  ]
					}""");
	}

	@Test
	void speaksTextAsWav() {
		MvcTestResult result = mvc.post()
			.uri("/api/audio/text-to-speech")
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"text": "Hello. World.", "model": "kokoro", "voice": "bf_emma", "speed": 1.2}""")
			.exchange();

		assertThat(result).hasStatusOk().hasContentType("audio/wav").hasHeader("X-Audio-Millis", "200");
		assertThat(result.getResponse().getContentAsByteArray()).startsWith('R', 'I', 'F', 'F');
	}

	@Test
	void streamsChunksWithTheirPhonemes() throws Exception {
		MvcTestResult result = mvc.post()
			.uri("/api/audio/text-to-speech/stream")
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"text": "Hello. World.", "model": "kokoro"}""")
			.exchange();

		assertThat(result).hasStatusOk();
		String events = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
		assertThat(events).contains("event:chunk", "\"phonemes\":\"həlˈO\"", "\"phonemes\":\"wˈɜɹld\"",
				"event:done", "\"chunks\":2", "\"pauseMillis\":0");
	}

	@Test
	void rejectsAnUnknownVoice() {
		assertThat(mvc.post()
			.uri("/api/audio/text-to-speech")
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"text": "Hello.", "model": "kokoro", "voice": "nobody"}"""))
			.hasStatus(400);
	}

	@Test
	void rejectsBadRequestsBeforeLoadingAModel() {
		for (String body : List.of("""
				{"text": " ", "model": "kokoro"}""", """
				{"text": "Hello.", "model": "espeak"}""", """
				{"text": "Hello.", "model": "kokoro", "speed": 3}""", """
				{"text": "%s"}""".formatted("a".repeat(TextToSpeechController.MAX_TEXT_LENGTH + 1)))) {
			assertThat(mvc.post().uri("/api/audio/text-to-speech").contentType(MediaType.APPLICATION_JSON).content(body))
				.hasStatus(400);
		}
		verifyNoInteractions(cache);
	}

	/** Speaks each sentence as one chunk of 0.1 s of silence; its phonemes are canned. */
	private static final class FakeSynthesizer implements SpeechSynthesizer {

		private static final List<Voice> VOICES = List.of(new Voice("af_heart", "Heart", "Female", Locale.US),
				new Voice("bf_emma", "Emma", "Female", Locale.UK));

		@Override
		public AudioData synthesize(String text) {
			return synthesize(text, SpeechOptions.defaults());
		}

		@Override
		public AudioData synthesize(String text, SpeechOptions options) {
			int sentences = sentences(text, options).length;
			return new AudioData(new float[2400 * sentences], 24000);
		}

		@Override
		public void synthesize(String text, SpeechOptions options, Consumer<SpeechChunk> listener) {
			String[] sentences = sentences(text, options);
			for (int i = 0; i < sentences.length; i++) {
				String phonemes = sentences[i].startsWith("Hello") ? "həlˈO" : "wˈɜɹld";
				listener.accept(new SpeechChunk(i, sentences[i], phonemes, new AudioData(new float[2400], 24000)));
			}
		}

		private static String[] sentences(String text, SpeechOptions options) {
			if (options.voice() != null && VOICES.stream().noneMatch(v -> v.id().equals(options.voice()))) {
				throw new IllegalArgumentException("Unknown voice: " + options.voice());
			}
			return text.split("(?<=\\.)\\s+");
		}

		@Override
		public List<Voice> voices() {
			return VOICES;
		}

		@Override
		public void close() {
		}

	}

}
