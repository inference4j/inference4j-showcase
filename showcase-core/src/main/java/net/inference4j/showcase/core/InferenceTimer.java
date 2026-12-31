package net.inference4j.showcase.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Times inference calls and logs one line per call, so runs on different machines can be compared.
 *
 * <p>Only the model call is timed: not the upload, image decoding or response rendering, and not the model load
 * ({@link LoadedModelCache} logs that). Three shapes:
 * <ul>
 * <li>{@link #time} and {@link #measure}: one blocking call. Inside {@link #openRequestScope()}, the duration is
 * collected for the response {@code Server-Timing} header via {@link #serverTimingHeader()}.</li>
 * <li>{@link #stream}: a streamed call (tokens or audio chunks). Logs time to first item, total time, and rate.</li>
 * <li>{@link #session}: a WebSocket session with many calls. Logs a summary when the session ends.</li>
 * </ul>
 */
public class InferenceTimer {

	private static final Logger log = LoggerFactory.getLogger(InferenceTimer.class);

	private static final ThreadLocal<List<Timing>> REQUEST_TIMINGS = new ThreadLocal<>();

	private final boolean enabled;

	public InferenceTimer(boolean enabled) {
		this.enabled = enabled;
	}

	public boolean enabled() {
		return enabled;
	}

	/** Opens a request-scoped timing collector on the current thread. Close in a {@code finally} block / filter. */
	public RequestScope openRequestScope() {
		List<Timing> previous = REQUEST_TIMINGS.get();
		if (!enabled) {
			REQUEST_TIMINGS.remove();
			return () -> {
				if (previous != null) {
					REQUEST_TIMINGS.set(previous);
				}
			};
		}
		List<Timing> current = new ArrayList<>();
		REQUEST_TIMINGS.set(current);
		return () -> {
			if (previous == null) {
				REQUEST_TIMINGS.remove();
			}
			else {
				REQUEST_TIMINGS.set(previous);
			}
		};
	}

	/** Records a cold model load in the active request scope (if any) so {@code Server-Timing} exposes it. */
	public static void recordModelLoad(String model, long nanos) {
		List<Timing> timings = REQUEST_TIMINGS.get();
		if (timings != null) {
			timings.add(new Timing("model_load", model, nanos));
		}
	}

	/** Formats the current request scope's timings as an RFC {@code Server-Timing} header, or {@code null} if empty. */
	public static String serverTimingHeader() {
		List<Timing> timings = REQUEST_TIMINGS.get();
		if (timings == null || timings.isEmpty()) {
			return null;
		}
		return formatHeader(timings);
	}

	/** Formats a list of timings as a {@code Server-Timing} header value. */
	public static String formatHeader(List<Timing> timings) {
		return timings.stream()
			.map(t -> t.task() + ";dur=" + millis(t.nanos()) + ";desc=\""
					+ t.model().replace("\\", "\\\\").replace("\"", "\\\"") + "\"")
			.collect(Collectors.joining(", "));
	}

	@FunctionalInterface
	public interface RequestScope extends AutoCloseable {

		@Override
		void close();

	}

	/** A result and the time the call took. */
	public record Timed<T>(T value, long nanos) {

		public long millis() {
			return nanos / 1_000_000;
		}

	}

	/** One timed call, kept per request for the {@code Server-Timing} header. */
	public record Timing(String task, String model, long nanos) {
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
			List<Timing> timings = REQUEST_TIMINGS.get();
			if (timings != null) {
				timings.add(new Timing(task, model, nanos));
			}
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

	public static String millis(long nanos) {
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

		public <T> Consumer<T> wrap(Consumer<T> callback) {
			return item -> {
				if (items.getAndIncrement() == 0) {
					firstNanos = System.nanoTime() - start;
				}
				callback.accept(item);
			};
		}

		public void done() {
			done(items.get());
		}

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
