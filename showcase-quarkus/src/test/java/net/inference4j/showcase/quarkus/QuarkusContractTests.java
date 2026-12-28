package net.inference4j.showcase.quarkus;

import java.net.URI;

import io.quarkus.arc.ClientProxy;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import net.inference4j.showcase.core.GenaiGateway;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.UnsupportedGenaiGateway;
import net.inference4j.showcase.tck.ShowcaseContractTestSuite;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@QuarkusTest
class QuarkusContractTests extends ShowcaseContractTestSuite {

	@TestHTTPResource("/")
	URI base;

	@Inject
	LoadedModelCache cache;

	@Inject
	GenaiGateway genai;

	@Override
	protected URI baseUri() {
		return base;
	}

	@Override
	protected LoadedModelCache modelCache() {
		return cache;
	}

	@Test
	void genaiGatewayMatchesBuildProfile() throws Exception {
		Object actual = ClientProxy.unwrap(genai);
		if (actual instanceof UnsupportedGenaiGateway) {
			var res = post("/api/genai/text-generation", "application/json", """
					{"prompt": "hi", "model": "phi3"}""");
			assertThat(res.statusCode()).isEqualTo(501);
			assertThat(res.body()).contains("JVM mode");
		}
		else {
			assertThat(actual.getClass().getName()).isEqualTo("net.inference4j.showcase.genai.OnnxGenaiGateway");
		}
	}

}
