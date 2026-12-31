package net.inference4j.showcase.micronaut;

import java.net.URI;

import io.micronaut.context.annotation.Property;
import io.micronaut.runtime.server.EmbeddedServer;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import jakarta.inject.Inject;
import net.inference4j.showcase.core.GenaiGateway;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.UnsupportedGenaiGateway;
import net.inference4j.showcase.tck.ShowcaseContractTestSuite;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@MicronautTest
@Property(name = "micronaut.server.port", value = "-1")
@Property(name = "inference4j.dashboard.enabled", value = "false")
class MicronautContractTests extends ShowcaseContractTestSuite {

	@Inject
	EmbeddedServer server;

	@Inject
	LoadedModelCache cache;

	@Inject
	GenaiGateway genai;

	@Override
	protected URI baseUri() {
		return server.getURI();
	}

	@Override
	protected LoadedModelCache modelCache() {
		return cache;
	}

	@Test
	void genaiGatewayMatchesBuildProfile() throws Exception {
		if (genai instanceof UnsupportedGenaiGateway) {
			var res = post("/api/genai/text-generation", "application/json", """
					{"prompt": "hi", "model": "phi3"}""");
			assertThat(res.statusCode()).isEqualTo(501);
			assertThat(res.body()).contains("JVM mode");
		}
		else {
			assertThat(genai.getClass().getName()).isEqualTo("net.inference4j.showcase.genai.OnnxGenaiGateway");
		}
	}

}
