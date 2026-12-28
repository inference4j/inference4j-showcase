package net.inference4j.rag.quarkus;

import java.time.Duration;

import io.github.inference4j.model.ModelSource;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.Produces;
import net.inference4j.rag.core.RagAssistant;
import net.inference4j.showcase.core.LoadedModelCache;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@ApplicationScoped
public class RagQuarkusProducers {

	private LoadedModelCache modelCache;

	@Produces
	@ApplicationScoped
	LoadedModelCache loadedModelCache(Instance<ModelSource> modelSource,
			@ConfigProperty(name = "rag.model-cache.idle-timeout", defaultValue = "10m") Duration idleTimeout) {
		ModelSource source = modelSource.isResolvable() ? modelSource.get() : null;
		this.modelCache = new LoadedModelCache(source, idleTimeout);
		return this.modelCache;
	}

	@Produces
	@ApplicationScoped
	RagAssistant ragAssistant(LoadedModelCache cache) {
		return new RagAssistant(cache);
	}

	@PreDestroy
	void close() {
		if (modelCache != null) {
			modelCache.close();
		}
	}

}
