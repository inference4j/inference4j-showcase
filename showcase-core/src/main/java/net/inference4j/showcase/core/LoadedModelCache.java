package net.inference4j.showcase.core;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import io.github.inference4j.model.HuggingFaceModelSource;
import io.github.inference4j.model.ModelSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Lazy model cache with idle eviction, backed by the framework's {@link ModelSource}.
 * Named {@code LoadedModelCache} to avoid colliding with {@code io.github.inference4j.model.ModelCache}.
 */
public class LoadedModelCache implements AutoCloseable {

	private static final Logger log = LoggerFactory.getLogger(LoadedModelCache.class);

	private final ConcurrentHashMap<String, CacheEntry> cache = new ConcurrentHashMap<>();
	private final ModelSource modelSource;
	private final long idleTimeoutNanos;
	private final ScheduledExecutorService evictor;

	public LoadedModelCache(Duration idleTimeout) {
		this(HuggingFaceModelSource.defaultInstance(), idleTimeout, true);
	}

	public LoadedModelCache(ModelSource modelSource, Duration idleTimeout) {
		this(modelSource, idleTimeout, true);
	}

	public LoadedModelCache(ModelSource modelSource, Duration idleTimeout, boolean scheduleEviction) {
		this.modelSource = modelSource != null ? modelSource : HuggingFaceModelSource.defaultInstance();
		this.idleTimeoutNanos = idleTimeout.toNanos();
		if (scheduleEviction && this.idleTimeoutNanos > 0) {
			this.evictor = Executors.newSingleThreadScheduledExecutor(r -> {
				Thread t = new Thread(r, "showcase-model-cache-evictor");
				t.setDaemon(true);
				return t;
			});
			this.evictor.scheduleWithFixedDelay(this::evictStale, 60, 60, TimeUnit.SECONDS);
		}
		else {
			this.evictor = null;
		}
		log.info("LoadedModelCache initialized with idle timeout: {}", idleTimeout);
	}

	public ModelSource modelSource() {
		return modelSource;
	}

	@SuppressWarnings("unchecked")
	public <T> T get(String key, Supplier<T> factory) {
		CacheEntry entry = cache.compute(key, (k, existing) -> {
			if (existing != null) {
				existing.touch();
				return existing;
			}
			log.info("Loading model: {}", k);
			long start = System.nanoTime();
			Object model = factory.get();
			long nanos = System.nanoTime() - start;
			log.info("Model loaded: {} in {} ms", k, nanos / 1_000_000);
			InferenceTimer.recordModelLoad(k, nanos);
			return new CacheEntry(model);
		});
		return (T) entry.model;
	}

	/** Pre-populates a cache entry (intended for tests using fake models). */
	public void put(String key, Object model) {
		cache.put(key, new CacheEntry(model));
	}

	/** Removes all entries without closing them (intended for test reset). */
	public void clear() {
		cache.clear();
	}

	/** Returns whether a model with {@code key} is currently loaded. */
	public boolean contains(String key) {
		return cache.containsKey(key);
	}

	public void evictStale() {
		long now = System.nanoTime();
		for (Map.Entry<String, CacheEntry> entry : cache.entrySet()) {
			String key = entry.getKey();
			cache.compute(key, (k, existing) -> {
				if (existing == null) {
					return null;
				}
				if (now - existing.lastAccessed > idleTimeoutNanos) {
					log.info("Evicting idle model: {}", k);
					closeQuietly(existing.model);
					return null;
				}
				return existing;
			});
		}
	}

	@Override
	public void close() {
		if (evictor != null) {
			evictor.shutdownNow();
		}
		cache.forEach((key, entry) -> {
			log.info("Closing model: {}", key);
			closeQuietly(entry.model);
		});
		cache.clear();
	}

	private static void closeQuietly(Object model) {
		if (model instanceof AutoCloseable closeable) {
			try {
				closeable.close();
			}
			catch (Exception e) {
				log.warn("Error closing model", e);
			}
		}
	}

	private static final class CacheEntry {

		final Object model;
		volatile long lastAccessed;

		CacheEntry(Object model) {
			this.model = model;
			this.lastAccessed = System.nanoTime();
		}

		void touch() {
			this.lastAccessed = System.nanoTime();
		}

	}

}
