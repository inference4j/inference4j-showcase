package net.inference4j.showcase.boot;

import java.net.URI;

import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.tck.ShowcaseContractTestSuite;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = "inference4j.dashboard.enabled=false")
class BootContractTests extends ShowcaseContractTestSuite {

	@LocalServerPort
	int port;

	@Autowired
	LoadedModelCache cache;

	@Override
	protected URI baseUri() {
		return URI.create("http://localhost:" + port);
	}

	@Override
	protected LoadedModelCache modelCache() {
		return cache;
	}

}
