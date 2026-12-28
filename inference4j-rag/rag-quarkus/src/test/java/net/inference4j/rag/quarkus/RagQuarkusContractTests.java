package net.inference4j.rag.quarkus;

import java.net.URI;

import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import net.inference4j.rag.tck.RagContractTestSuite;

@QuarkusTest
class RagQuarkusContractTests extends RagContractTestSuite {

	@TestHTTPResource("/")
	URI base;

	@Override
	protected URI baseUri() {
		return base;
	}

}
