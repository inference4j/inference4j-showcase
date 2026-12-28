package net.inference4j.rag.micronaut;

import java.net.URI;

import io.micronaut.context.annotation.Property;
import io.micronaut.runtime.server.EmbeddedServer;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import jakarta.inject.Inject;
import net.inference4j.rag.tck.RagContractTestSuite;

@MicronautTest
@Property(name = "micronaut.server.port", value = "-1")
@Property(name = "inference4j.dashboard.enabled", value = "false")
class RagMicronautContractTests extends RagContractTestSuite {

	@Inject
	EmbeddedServer server;

	@Override
	protected URI baseUri() {
		return server.getURI();
	}

}
