package net.inference4j.showcase.tck;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import javax.imageio.ImageIO;

import io.github.inference4j.audio.SpeechChunk;
import io.github.inference4j.audio.SpeechOptions;
import io.github.inference4j.audio.SpeechSynthesizer;
import io.github.inference4j.audio.Voice;
import io.github.inference4j.generation.GenerationResult;
import io.github.inference4j.nlp.ChoiceAnswer;
import io.github.inference4j.nlp.DecisionAnswer;
import io.github.inference4j.nlp.DecisionModel;
import io.github.inference4j.nlp.DecisionRequest;
import io.github.inference4j.nlp.Decisions;
import io.github.inference4j.nlp.QueryDocumentPair;
import io.github.inference4j.nlp.ScaleAnswer;
import io.github.inference4j.nlp.SearchReranker;
import io.github.inference4j.nlp.TextClassification;
import io.github.inference4j.nlp.TextClassifier;
import io.github.inference4j.nlp.TextGenerator;
import io.github.inference4j.nlp.YesNoAnswer;
import io.github.inference4j.preprocessing.audio.AudioData;
import io.github.inference4j.vision.Colormap;
import io.github.inference4j.vision.DepthEstimator;
import io.github.inference4j.vision.DepthMap;
import io.github.inference4j.vision.TextDetector;
import io.github.inference4j.vision.TextRegion;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.nlp.DecisionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Shared black-box HTTP + SSE + WebSocket contract suite executed against Spring Boot, Quarkus, and Micronaut
 * using stubbed models in {@link LoadedModelCache} (zero model downloads).
 */
public abstract class ShowcaseContractTestSuite {

	protected final HttpClient http = HttpClient.newBuilder()
		.connectTimeout(Duration.ofSeconds(5))
		.build();

	protected abstract URI baseUri();

	protected abstract LoadedModelCache modelCache();

	@BeforeEach
	void seedFakeModels() {
		LoadedModelCache cache = modelCache();
		cache.clear();
		cache.put("distilbert-sentiment", new FakeSentimentClassifier());
		cache.put("rerank-minilm", new FakeReranker(Map.of("cat", 0.9f, "dog", 0.4f)));
		cache.put("rerank-bge-int8", new FakeReranker(Map.of("cat", 0.3f, "dog", 0.8f)));
		cache.put("tts-kokoro", new FakeSynthesizer());
		cache.put("gpt2", new FakeTextGenerator());
		cache.put("depth-anything", new FakeDepthEstimator());
		cache.put("craft-cpu", new FakeTextDetector());
		cache.put(DecisionService.CACHE_KEY, new FakeDecisionModel());
	}

	@Test
	void servesSharedStaticAssetsFromMetaInfResources() throws Exception {
		HttpResponse<String> index = get("/");
		assertThat(index.statusCode()).isEqualTo(200);
		assertThat(index.body()).contains("<html");

		HttpResponse<String> css = get("/css/style.css");
		assertThat(css.statusCode()).isEqualTo(200);
		assertThat(css.body()).isNotBlank();

		HttpResponse<String> sse = get("/js/sse.js");
		assertThat(sse.statusCode()).isEqualTo(200);
		assertThat(sse.body()).contains("readSseEvents");

		HttpResponse<String> decisionPage = get("/decision.html");
		assertThat(decisionPage.statusCode()).isEqualTo(200);
		assertThat(decisionPage.body()).contains("Decision Model");

		HttpResponse<String> decisionJs = get("/js/decision.js");
		assertThat(decisionJs.statusCode()).isEqualTo(200);
		assertThat(decisionJs.body()).contains("/api/nlp/decision");
	}

	@Test
	void listsAvailableAccelerators() throws Exception {
		HttpResponse<String> res = get("/api/system/accelerators");
		assertThat(res.statusCode()).isEqualTo(200);
		assertThat(res.body()).contains("\"id\":\"cpu\"");
	}

	@Test
	void acceptsRawTextPlainOnSentiment() throws Exception {
		HttpResponse<String> res = post("/api/nlp/sentiment", "text/plain", "I love Java!");
		assertThat(res.statusCode()).isEqualTo(200);
		assertThat(res.body()).contains("POSITIVE");
		assertThat(res.headers().firstValue("Server-Timing")).isPresent();
	}

	@Test
	void ranksDocumentsAndReportsServerTiming() throws Exception {
		HttpResponse<String> res = post("/api/nlp/rerank", "application/json", """
				{"query": "pets", "documents": ["a dog", "a cat"], "models": ["bge", "minilm"]}""");
		assertThat(res.statusCode()).isEqualTo(200);
		assertThat(res.body()).contains("\"model\":\"minilm\"").contains("\"model\":\"bge\"");
		assertThat(res.headers().firstValue("Server-Timing").orElse(""))
			.matches("rerank;dur=\\d+\\.\\d;desc=\"rerank-minilm\", rerank;dur=\\d+\\.\\d;desc=\"rerank-bge-int8\"");
	}

	@Test
	void evaluatesTypedDecisionsAndReportsServerTiming() throws Exception {
		HttpResponse<String> res = post("/api/nlp/decision", "application/json", """
				{
				  "text": "Checkout API is returning 502 errors.",
				  "instructions": "Route production outages to engineering.",
				  "questions": [
				    {
				      "id": "team",
				      "type": "choice",
				      "text": "Which team?",
				      "options": [
				        {"key": "billing", "description": "Invoices"},
				        {"key": "engineering", "description": "Outages"}
				      ]
				    },
				    {
				      "id": "escalate",
				      "type": "yes_no",
				      "text": "Escalate now?",
				      "yesWhen": "Outage",
				      "noWhen": "Question"
				    },
				    {
				      "id": "severity",
				      "type": "scale",
				      "text": "Severity?",
				      "options": [
				        {"key": "low", "description": null},
				        {"key": "high", "description": null}
				      ]
				    }
				  ]
				}""");
		assertThat(res.statusCode()).isEqualTo(200);
		assertThat(res.body()).contains("\"model\":\"GLiClass v4 Edge\"")
			.contains("\"winner\":\"engineering\"")
			.contains("\"yesNoValue\":true")
			.contains("\"scaleIndex\":1");
		assertThat(res.headers().firstValue("Server-Timing").orElse(""))
			.matches("decision;dur=\\d+\\.\\d;desc=\"decision-gliclass-v4-edge\"");

		HttpResponse<String> bad = post("/api/nlp/decision", "application/json", """
				{"text": "hi", "questions": []}""");
		assertThat(bad.statusCode()).isEqualTo(400);
		assertThat(bad.body()).contains("\"detail\"").contains("\"message\"");
	}

	@Test
	void returnsStructured400ErrorBody() throws Exception {
		HttpResponse<String> res = post("/api/nlp/rerank", "application/json", """
				{"query": " ", "documents": ["a"]}""");
		assertThat(res.statusCode()).isEqualTo(400);
		assertThat(res.body()).contains("\"detail\"").contains("\"message\"");
	}

	@Test
	void returnsWavAndCustomHeadersForTextToSpeech() throws Exception {
		HttpResponse<byte[]> res = http.send(HttpRequest.newBuilder(uri("/api/audio/text-to-speech"))
			.header("Content-Type", "application/json")
			.POST(HttpRequest.BodyPublishers.ofString("""
					{"text": "Hello. World.", "model": "kokoro", "voice": "bf_emma", "speed": 1.2}"""))
			.build(), HttpResponse.BodyHandlers.ofByteArray());
		assertThat(res.statusCode()).isEqualTo(200);
		assertThat(res.headers().firstValue("Content-Type").orElse("")).startsWith("audio/wav");
		assertThat(res.headers().firstValue("X-Audio-Millis")).contains("200");
		assertThat(res.headers().firstValue("X-Synthesis-Millis")).isPresent();
		assertThat(res.body()).startsWith('R', 'I', 'F', 'F');
	}

	@Test
	void streamsNormalizedJsonTokensPreservingNewlines() throws Exception {
		HttpResponse<String> res = post("/api/nlp/gpt2", "application/json", """
				{"prompt": "hi", "model": "gpt2"}""");
		assertThat(res.statusCode()).isEqualTo(200);
		assertThat(res.headers().firstValue("Content-Type").orElse("")).contains("text/event-stream");
		assertThat(res.body()).containsPattern("event:\\s?token")
			.contains("\"text\":\"Hello\\nworld\"")
			.containsPattern("event:\\s?done")
			.contains("\"tokenCount\":2");
	}

	@Test
	void streamsTextToSpeechChunks() throws Exception {
		HttpResponse<String> res = post("/api/audio/text-to-speech/stream", "application/json", """
				{"text": "Hello. World.", "model": "kokoro"}""");
		assertThat(res.statusCode()).isEqualTo(200);
		assertThat(res.body()).containsPattern("event:\\s?chunk")
			.contains("\"phonemes\":\"həlˈO\"")
			.containsPattern("event:\\s?done")
			.contains("\"chunks\":2");
	}

	@Test
	void returnsPngWithCustomHeadersOnMultipartVisionEndpoints() throws Exception {
		byte[] png = tinyPng();
		HttpResponse<byte[]> depth = postMultipart("/api/vision/depth-estimation", "image", "tiny.png", "image/png",
				png, Map.of("colormap", "TURBO"));
		assertThat(depth.statusCode()).isEqualTo(200);
		assertThat(depth.headers().firstValue("Content-Type").orElse("")).startsWith("image/png");
		assertThat(depth.headers().firstValue("X-Depth-Min")).isPresent();
		assertThat(depth.headers().firstValue("X-Depth-Max")).isPresent();

		HttpResponse<byte[]> textDet = postMultipart("/api/vision/text-detection", "image", "tiny.png", "image/png",
				png, Map.of("device", "cpu"));
		assertThat(textDet.statusCode()).isEqualTo(200);
		assertThat(textDet.headers().firstValue("Content-Type").orElse("")).startsWith("image/png");
		assertThat(textDet.headers().firstValue("X-Region-Count")).contains("0");
		assertThat(textDet.headers().firstValue("X-Inference-Device")).contains("CPU");
		assertThat(textDet.headers().firstValue("X-Inference-Millis")).isPresent();
	}

	@Test
	void returns410WhenSegmentationSessionExpired() throws Exception {
		HttpResponse<String> res = post("/api/vision/segmentation/segment", "application/json", """
				{"id": "missing-id", "clicks": [{"x": 10, "y": 10, "foreground": true}]}""");
		assertThat(res.statusCode()).isEqualTo(410);
		assertThat(res.body()).contains("expired");
	}

	@Test
	void rejectsUnknownLiveTranscriptionModelOverWebSocket() throws Exception {
		URI wsUri = URI.create(baseUri().toString().replaceFirst("^http", "ws")
				+ "/ws/audio/live-transcription?model=unknown&sampleRate=16000");
		List<String> messages = new CopyOnWriteArrayList<>();
		CompletableFuture<Void> closed = new CompletableFuture<>();
		WebSocket ws = http.newWebSocketBuilder()
			.buildAsync(wsUri, new WebSocket.Listener() {
				@Override
				public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
					messages.add(data.toString());
					webSocket.request(1);
					return null;
				}

				@Override
				public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
					closed.complete(null);
					return null;
				}
			})
			.get(5, TimeUnit.SECONDS);
		closed.get(5, TimeUnit.SECONDS);
		assertThat(ws.isOutputClosed() || ws.isInputClosed()).isTrue();
		assertThat(String.join("", messages)).contains("Unknown model");
	}

	protected URI uri(String path) {
		String base = baseUri().toString();
		if (base.endsWith("/")) {
			base = base.substring(0, base.length() - 1);
		}
		return URI.create(base + path);
	}

	protected HttpResponse<String> get(String path) throws Exception {
		return http.send(HttpRequest.newBuilder(uri(path)).GET().build(),
				HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
	}

	protected HttpResponse<String> post(String path, String contentType, String body) throws Exception {
		return http.send(HttpRequest.newBuilder(uri(path))
			.header("Content-Type", contentType)
			.POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
			.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
	}

	protected HttpResponse<byte[]> postMultipart(String path, String fileField, String filename, String fileType,
			byte[] fileBytes, Map<String, String> fields) throws Exception {
		String boundary = "----inference4jTckBoundary";
		var out = new ByteArrayOutputStream();
		for (var entry : fields.entrySet()) {
			out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + entry.getKey() + "\"\r\n\r\n"
					+ entry.getValue() + "\r\n").getBytes(StandardCharsets.UTF_8));
		}
		out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + fileField + "\"; filename=\""
				+ filename + "\"\r\nContent-Type: " + fileType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
		out.write(fileBytes);
		out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
		return http.send(HttpRequest.newBuilder(uri(path))
			.header("Content-Type", "multipart/form-data; boundary=" + boundary)
			.POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray()))
			.build(), HttpResponse.BodyHandlers.ofByteArray());
	}

	private static byte[] tinyPng() throws IOException {
		var img = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
		var out = new ByteArrayOutputStream();
		ImageIO.write(img, "png", out);
		return out.toByteArray();
	}

	private static final class FakeSentimentClassifier implements TextClassifier {

		@Override
		public List<TextClassification> classify(String input) {
			return List.of(new TextClassification("POSITIVE", 0, 0.99f));
		}

		@Override
		public List<TextClassification> classify(String input, int topK) {
			return classify(input);
		}

		@Override
		public void close() {
		}

	}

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

	private static final class FakeSynthesizer implements SpeechSynthesizer {

		private static final List<Voice> VOICES = List.of(
				new Voice("af_heart", "Heart", "Female", Locale.US),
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

	private static final class FakeTextGenerator implements TextGenerator {

		@Override
		public GenerationResult generate(String prompt) {
			return generate(prompt, s -> {
			});
		}

		@Override
		public GenerationResult generate(String prompt, Consumer<String> onToken) {
			onToken.accept("Hello\nworld");
			return new GenerationResult("Hello\nworld", 1, 2, Duration.ofMillis(100));
		}

		@Override
		public void close() {
		}

	}

	private static final class FakeDepthEstimator implements DepthEstimator {

		@Override
		public DepthMap estimate(BufferedImage image) {
			return new DepthMap(new float[][] { { 0.1f, 0.9f }, { 0.2f, 0.8f } }, 2, 2);
		}

		@Override
		public DepthMap estimate(Path imagePath) {
			return estimate((BufferedImage) null);
		}

		@Override
		public void close() {
		}

	}

	private static final class FakeTextDetector implements TextDetector {

		@Override
		public List<TextRegion> detect(BufferedImage image) {
			return List.of();
		}

		@Override
		public List<TextRegion> detect(Path imagePath) {
			return List.of();
		}

		@Override
		public void close() {
		}

	}

	private static final class FakeDecisionModel implements DecisionModel {

		@Override
		public Decisions decide(DecisionRequest request) {
			Map<String, DecisionAnswer> answers = new LinkedHashMap<>();
			answers.put("team", new ChoiceAnswer("engineering", 0.85f, Map.of(
					"billing", 0.15f,
					"engineering", 0.85f)));
			answers.put("escalate", new YesNoAnswer(true, 0.91f, 0.91f));
			answers.put("severity", new ScaleAnswer(1, "high", 0.92f, 0.92f, List.of(0.08f, 0.92f)));
			return new Decisions(answers);
		}

		@Override
		public void close() {
		}

	}

}
