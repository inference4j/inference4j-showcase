package net.inference4j.rag.boot;

import java.net.URI;

import net.inference4j.rag.tck.RagContractTestSuite;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = "inference4j.dashboard.enabled=false")
class RagBootContractTests extends RagContractTestSuite {

	@LocalServerPort
	int port;

	@Override
	protected URI baseUri() {
		return URI.create("http://localhost:" + port);
	}

}
