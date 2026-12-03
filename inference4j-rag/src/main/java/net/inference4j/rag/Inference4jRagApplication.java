package net.inference4j.rag;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class Inference4jRagApplication {

	public static void main(String[] args) {
		SpringApplication.run(Inference4jRagApplication.class, args);
	}

}
