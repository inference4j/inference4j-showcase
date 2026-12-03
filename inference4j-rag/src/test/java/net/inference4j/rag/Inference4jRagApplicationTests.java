package net.inference4j.rag;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// Models load lazily through ModelCache, so starting the context downloads nothing
@SpringBootTest
class Inference4jRagApplicationTests {

	@Test
	void contextLoads() {
	}

}
