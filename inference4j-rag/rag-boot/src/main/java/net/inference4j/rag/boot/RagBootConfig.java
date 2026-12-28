package net.inference4j.rag.boot;

import java.time.Duration;

import io.github.inference4j.model.ModelSource;
import net.inference4j.rag.core.RagAssistant;
import net.inference4j.showcase.core.LoadedModelCache;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RagBootConfig {

	@Bean(destroyMethod = "close")
	LoadedModelCache loadedModelCache(ObjectProvider<ModelSource> modelSource,
			@Value("${rag.model-cache.idle-timeout:10m}") Duration idleTimeout) {
		return new LoadedModelCache(modelSource.getIfAvailable(), idleTimeout);
	}

	@Bean
	RagAssistant ragAssistant(LoadedModelCache cache) {
		return new RagAssistant(cache);
	}

}
