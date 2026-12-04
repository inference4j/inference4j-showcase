package net.inference4j.showcase;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * Times inference calls and logs one line per call, so runs on different machines can be compared.
 *
 * <p>Only the model call is timed: not the upload, image decoding or response rendering, and not the model load
 * ({@link ModelCache} logs that). Three shapes:
 * <ul>
 * <li>{@link #time} and {@link #measure}: one blocking call. On a request thread the duration is also added to the
 * response as a {@code Server-Timing} header ({@link ServerTimingAdvice}).</li>
 * <li>{@link #stream}: a streamed call (tokens or audio chunks). Logs the time to the first item, the total time and
 * the item rate.</li>
 * <li>{@link #session}: a WebSocket session with many calls. Logs a summary when the session ends.</li>
 * </ul>
 *
 * <p>{@code showcase.timing.enabled} (default {@code true}) turns the logs and the header off; the calls themselves
 * are unchanged, and {@link #measure} still returns the duration for responses that show it.
 */
@Component
public class InferenceTimer {

	static final String TIMINGS_ATTRIBUTE = InferenceTimer.class.getName() + ".timings";

	private static final Logger log = LoggerFactory.getLogger(InferenceTimer.class);

	private final boolean enabled;

	public InferenceTimer(@Value("${showcase.timing.enabled:true}") boolean enabled) {
		this.enabled = enabled;
	}

	public boolean enabled() {
		return enabled;
	}

	/** A result and the time the call took. */
	public record Timed<T>(T value, long nanos) {

		public long millis() {
			return nanos / 1_000_000;
		}

	}

	/** One timed call, kept per request for the {@code Server-Timing} header. */
	record Timing(String task, String model, long nanos) {
	}

	/** Runs {@code call}, logs its duration and returns its result. */
	public <T> T time(String task, String model, Supplier<T> call) {
		return measure(task, model, call).value();
	}

	/** Runs {@code call}, logs its duration and returns the result with the duration. */
	public <T> Timed<T> measure(String task, String model, Supplier<T> call) {
		long start = System.nanoTime();
		T value = call.get();
		long nanos = System.nanoTime() - start;
		if (enabled) {
			log.info("inference task={} model={} ms={}", task, model, millis(nanos));
			remember(new Timing(task, model, nanos));
		}
		return new Timed<>(value, nanos);
	}

	/** Starts timing a streamed call. Create it right before the call, after the model is loaded. */
	public Stream stream(String task, String model, String unit) {
		return new Stream(task, model, unit);
	}

	/** Starts collecting the calls of one WebSocket session. */
	public Session session(String task, String model) {
		return new Session(task, model);
	}

	@SuppressWarnings("unchecked")
	private static void remember(Timing timing) {
		RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
		if (attributes == null) {
			return; // not on a request thread (SSE executor, WebSocket)
		}
		var timings = (List<Timing>) attributes.getAttribute(TIMINGS_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
		if (timings == null) {
			timings = new ArrayList<>();
			attributes.setAttribute(TIMINGS_ATTRIBUTE, timings, RequestAttributes.SCOPE_REQUEST);
		}
		timings.add(timing);
	}

	static String millis(long nanos) {
		return String.format(Locale.ROOT, "%.1f", nanos / 1e6);
	}

	/** Times a streamed call: wrap the item callback, then call {@link #done} when the call returns. */
	public final class Stream {

		private final String task;
		private final String model;
		private final String unit;
		private final long start = System.nanoTime();
		private final AtomicInteger items = new AtomicInteger();
		private volatile long firstNanos = -1;

		private Stream(String task, String model, String unit) {
			this.task = task;
			this.model = model;
			this.unit = unit;
		}

		/** Wraps the callback that receives each item, to note when the first one arrives. */
		public <T> Consumer<T> wrap(Consumer<T> callback) {
			return item -> {
				if (items.getAndIncrement() == 0) {
					firstNanos = System.nanoTime() - start;
				}
				callback.accept(item);
			};
		}

		/** Logs the stream, counting the callback calls as items. */
		public void done() {
			done(items.get());
		}

		/** Logs the stream with an item count from the result (for example generated tokens). */
		public void done(int count) {
			if (!enabled) {
				return;
			}
			long total = System.nanoTime() - start;
			String rate = total > 0 ? String.format(Locale.ROOT, "%.1f", count / (total / 1e9)) : "0";
			log.info("inference task={} model={} first_ms={} ms={} {}={} {}_per_s={}", task, model,
					firstNanos < 0 ? "-" : millis(firstNanos), millis(total), unit, count, unit, rate);
		}

	}

	/** Collects the calls of a WebSocket session and logs a summary at the end. */
	public final class Session {

		private final String task;
		private final String model;
		private final List<Long> calls = new ArrayList<>();
		private double audioSeconds;

		private Session(String task, String model) {
			this.task = task;
			this.model = model;
		}

		/** Runs one call of the session; {@code audioSeconds} is the audio it processed (0 if none). */
		public void time(double audioSeconds, Runnable call) {
			long start = System.nanoTime();
			try {
				call.run();
			}
			finally {
				long nanos = System.nanoTime() - start;
				synchronized (this) {
					calls.add(nanos);
					this.audioSeconds += audioSeconds;
				}
			}
		}

		/** Logs the summary: calls, total, mean, p95 and max per call, and the real-time factor. */
		public synchronized void close() {
			if (!enabled || calls.isEmpty()) {
				return;
			}
			long[] sorted = calls.stream().mapToLong(Long::longValue).sorted().toArray();
			long total = Arrays.stream(sorted).sum();
			long p95 = sorted[Math.min(sorted.length - 1, (int) Math.ceil(sorted.length * 0.95) - 1)];
			String rtf = audioSeconds > 0 ? String.format(Locale.ROOT, "%.3f", total / 1e9 / audioSeconds) : "-";
			log.info("inference task={} model={} session calls={} ms={} mean_ms={} p95_ms={} max_ms={} audio_s={} rtf={}",
					task, model, sorted.length, millis(total), millis(total / sorted.length), millis(p95),
					millis(sorted[sorted.length - 1]), String.format(Locale.ROOT, "%.1f", audioSeconds), rtf);
		}

	}

}
