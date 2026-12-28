package net.inference4j.showcase.core.audio;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import io.github.inference4j.audio.MoonshineRecognizer;
import io.github.inference4j.audio.SileroVadDetector;
import io.github.inference4j.audio.TranscriptLine;
import io.github.inference4j.audio.TranscriptListener;
import io.github.inference4j.audio.TranscriptionStream;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Pure-Java live transcription session manager shared by Spring WebSocket and Quarkus WebSockets Next.
 */
public class LiveTranscriptionService {

	private static final Logger log = LoggerFactory.getLogger(LiveTranscriptionService.class);

	private static final Map<String, String> MODELS = Map.of(
			"tiny", "inference4j/moonshine-streaming-tiny-en",
			"small", "inference4j/moonshine-streaming-small-en");

	private final LoadedModelCache cache;
	private final InferenceTimer timer;

	public LiveTranscriptionService(LoadedModelCache cache, InferenceTimer timer) {
		this.cache = cache;
		this.timer = timer;
	}

	public boolean isKnownModel(String model) {
		return model != null && MODELS.containsKey(model);
	}

	public LiveSession open(String model, int sampleRate, Consumer<String> sendJson) {
		if (!isKnownModel(model)) {
			sendJson.accept(errorJson("Unknown model: " + model));
			throw new BadRequestException("Unknown model: " + model);
		}
		if (sampleRate <= 0) {
			sendJson.accept(errorJson("Invalid sampleRate: " + sampleRate));
			throw new BadRequestException("Invalid sampleRate: " + sampleRate);
		}
		long[] timing = new long[1];
		MoonshineRecognizer recognizer = recognizer(model);
		TranscriptionStream stream = recognizer.stream(vad(model))
			.listener(new TranscriptListener() {
				@Override
				public void onLineStarted(TranscriptLine line) {
					sendJson.accept(lineJson("started", line, sinceMillis(timing[0])));
				}

				@Override
				public void onLineTextChanged(TranscriptLine line) {
					sendJson.accept(lineJson("changed", line, sinceMillis(timing[0])));
				}

				@Override
				public void onLineCompleted(TranscriptLine line) {
					sendJson.accept(lineJson("completed", line, sinceMillis(timing[0])));
				}
			})
			.build();
		InferenceTimer.Session timings = timer.session("live-transcription", "moonshine-" + model);
		sendJson.accept("{\"type\":\"ready\"}");
		log.info("Live transcription started: model={}, sampleRate={}", model, sampleRate);
		return new LiveSession(model, sampleRate, stream, timing, timings, sendJson);
	}

	private MoonshineRecognizer recognizer(String model) {
		return cache.get("moonshine-" + model,
				() -> MoonshineRecognizer.builder().modelSource(cache.modelSource()).modelId(MODELS.get(model)).build());
	}

	private SileroVadDetector vad(String model) {
		return cache.get("silero-vad-live-" + model,
				() -> SileroVadDetector.builder().modelSource(cache.modelSource()).build());
	}

	public final class LiveSession implements AutoCloseable {

		private final String model;
		private final int sampleRate;
		private final TranscriptionStream stream;
		private final long[] timing;
		private final InferenceTimer.Session timings;
		private final Consumer<String> sendJson;

		private LiveSession(String model, int sampleRate, TranscriptionStream stream, long[] timing,
				InferenceTimer.Session timings, Consumer<String> sendJson) {
			this.model = model;
			this.sampleRate = sampleRate;
			this.stream = stream;
			this.timing = timing;
			this.timings = timings;
			this.sendJson = sendJson;
		}

		public void handleAudio(ByteBuffer payload) {
			// Touch cache entries so active streams are never evicted while in use
			recognizer(model);
			vad(model);
			FloatBuffer floats = payload.duplicate().order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
			float[] samples = new float[floats.remaining()];
			floats.get(samples);

			timing[0] = System.nanoTime();
			try {
				timings.time((double) samples.length / sampleRate, () -> stream.addAudio(samples, sampleRate));
			}
			catch (RuntimeException e) {
				log.warn("Live transcription failed", e);
				sendJson.accept(errorJson(e.getMessage()));
			}
		}

		public void handleText(String text) {
			if (text != null && "stop".equals(text.trim())) {
				timing[0] = System.nanoTime();
				try {
					timings.time(0, stream::flush);
				}
				catch (RuntimeException e) {
					log.warn("Live transcription flush failed", e);
					sendJson.accept(errorJson(e.getMessage()));
				}
			}
		}

		@Override
		public void close() {
			try {
				stream.close();
			}
			catch (RuntimeException e) {
				log.debug("Error closing stream", e);
			}
			timings.close();
			log.info("Live transcription ended: model={}", model);
		}

	}

	private static long sinceMillis(long startNanos) {
		return startNanos == 0 ? 0 : (System.nanoTime() - startNanos) / 1_000_000;
	}

	private static String lineJson(String type, TranscriptLine line, long latencyMs) {
		return "{\"type\":\"" + type + "\",\"id\":" + line.id() + ",\"text\":" + quote(line.text())
				+ ",\"start\":" + seconds(line.start().toMillis()) + ",\"end\":" + seconds(line.end().toMillis())
				+ ",\"latencyMs\":" + latencyMs + "}";
	}

	public static String errorJson(String message) {
		return "{\"type\":\"error\",\"message\":" + quote(String.valueOf(message)) + "}";
	}

	private static String seconds(long millis) {
		return String.format(Locale.ROOT, "%.2f", millis / 1000.0);
	}

	private static String quote(String text) {
		StringBuilder sb = new StringBuilder("\"");
		for (char c : text.toCharArray()) {
			switch (c) {
				case '"' -> sb.append("\\\"");
				case '\\' -> sb.append("\\\\");
				case '\n' -> sb.append("\\n");
				case '\r' -> sb.append("\\r");
				case '\t' -> sb.append("\\t");
				default -> {
					if (c < 0x20) {
						sb.append(String.format("\\u%04x", (int) c));
					}
					else {
						sb.append(c);
					}
				}
			}
		}
		return sb.append('"').toString();
	}

}
