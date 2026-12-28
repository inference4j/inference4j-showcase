package net.inference4j.showcase.quarkus;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;

import io.smallrye.common.annotation.Blocking;
import io.smallrye.mutiny.Multi;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.sse.OutboundSseEvent;
import jakarta.ws.rs.sse.Sse;
import net.inference4j.showcase.core.GenaiGateway;
import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.multipart.FileUpload;

@Path("/api/genai")
@Blocking
public class GenaiResource {

	public record GenerateRequest(String prompt, String model) {
	}

	@Inject GenaiGateway genai;
	@Inject Sse sse;

	@POST
	@Path("/text-generation")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.SERVER_SENT_EVENTS)
	public Multi<OutboundSseEvent> generateText(GenerateRequest request) {
		String model = request == null ? null : request.model();
		String prompt = request == null ? "" : request.prompt();
		genai.validateTextGeneration(model);
		return SseSupport.stream(sse, send -> genai.generateText(model, prompt,
				token -> send.accept(new SseSupport.Event("token", token)),
				done -> send.accept(new SseSupport.Event("done", done))));
	}

	@POST
	@Path("/vision-language")
	@Consumes(MediaType.MULTIPART_FORM_DATA)
	@Produces(MediaType.SERVER_SENT_EVENTS)
	public Multi<OutboundSseEvent> generateVisionLanguage(@RestForm("image") FileUpload file,
			@RestForm("prompt") String prompt,
			@RestForm("model") @DefaultValue("phi3-vision") String model) throws IOException {
		genai.validateVisionLanguage(file == null ? 0 : file.size(), prompt, model);
		byte[] bytes = Files.readAllBytes(file.uploadedFile());
		String filename = file.fileName();
		return SseSupport.stream(sse, send -> {
			try (InputStream in = new ByteArrayInputStream(bytes)) {
				genai.generateVisionLanguage(in, filename, prompt, model,
						token -> send.accept(new SseSupport.Event("token", token)),
						done -> send.accept(new SseSupport.Event("done", done)));
			}
		});
	}

}
