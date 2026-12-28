package net.inference4j.showcase.micronaut;

import java.net.URI;

import io.micronaut.context.annotation.Property;
import io.micronaut.runtime.server.EmbeddedServer;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import jakarta.inject.Inject;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.tck.ShowcaseContractTestSuite;

@MicronautTest
@Property(name = "micronaut.server.port", value = "-1")
@Property(name = "inference4j.dashboard.enabled", value = "false")
class MicronautContractTests extends ShowcaseContractTestSuite {

	@Inject
	EmbeddedServer server;

	@Inject
	LoadedModelCache cache;

	@Override
	protected URI baseUri() {
		return server.getURI();
	}

	@Override
	protected LoadedModelCache modelCache() {
		return cache;
	}

}
