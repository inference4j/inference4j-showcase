package net.inference4j.rag.micronaut;

import java.time.Duration;

import io.github.inference4j.model.ModelSource;
import io.micronaut.context.BeanProvider;
import io.micronaut.context.annotation.Bean;
import io.micronaut.context.annotation.Factory;
import io.micronaut.context.annotation.Value;
import jakarta.inject.Singleton;
import net.inference4j.rag.core.RagAssistant;
import net.inference4j.showcase.core.LoadedModelCache;

@Factory
public class RagMicronautFactory {

	@Singleton
	@Bean(preDestroy = "close")
	LoadedModelCache loadedModelCache(BeanProvider<ModelSource> modelSource,
			@Value("${rag.model-cache.idle-timeout:10m}") Duration idleTimeout) {
		return new LoadedModelCache(modelSource.isUnique() ? modelSource.get() : null, idleTimeout);
	}

	@Singleton
	RagAssistant ragAssistant(LoadedModelCache cache) {
		return new RagAssistant(cache);
	}

}
