package net.inference4j.showcase.micronaut;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.concurrent.ExecutorService;

import io.micronaut.core.annotation.Nullable;
import io.micronaut.http.MediaType;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Part;
import io.micronaut.http.annotation.Post;
import io.micronaut.http.annotation.Produces;
import io.micronaut.http.multipart.CompletedFileUpload;
import io.micronaut.http.sse.Event;
import io.micronaut.scheduling.TaskExecutors;
import io.micronaut.scheduling.annotation.ExecuteOn;
import jakarta.inject.Named;
import net.inference4j.showcase.core.GenaiGateway;
import org.reactivestreams.Publisher;

@Controller("/api/genai")
@ExecuteOn(TaskExecutors.BLOCKING)
public class GenaiController {

	public record GenerateRequest(String prompt, String model) {
	}

	private final GenaiGateway genai;
	private final ExecutorService executor;

	public GenaiController(GenaiGateway genai, @Named("showcase-sse") ExecutorService executor) {
		this.genai = genai;
		this.executor = executor;
	}

	@Post("/text-generation")
	@Produces(MediaType.TEXT_EVENT_STREAM)
	public Publisher<Event<Object>> generateText(@Body @Nullable GenerateRequest request) {
		String model = request == null ? null : request.model();
		String prompt = request == null ? "" : request.prompt();
		genai.validateTextGeneration(model);
		return SseSupport.stream(executor, send -> genai.generateText(model, prompt,
				token -> send.accept(new SseSupport.SseEvent("token", token)),
				done -> send.accept(new SseSupport.SseEvent("done", done))));
	}

	@Post(value = "/vision-language", consumes = MediaType.MULTIPART_FORM_DATA)
	@Produces(MediaType.TEXT_EVENT_STREAM)
	public Publisher<Event<Object>> generateVisionLanguage(@Part("image") CompletedFileUpload file,
			@Part("prompt") String prompt,
			@Nullable @Part("model") String model) throws IOException {
		String resolvedModel = model != null ? model : "phi3-vision";
		genai.validateVisionLanguage(file.getSize(), prompt, resolvedModel);
		byte[] bytes = file.getBytes();
		String filename = file.getFilename();
		return SseSupport.stream(executor, send -> {
			try (var in = new ByteArrayInputStream(bytes)) {
				genai.generateVisionLanguage(in, filename, prompt, resolvedModel,
						token -> send.accept(new SseSupport.SseEvent("token", token)),
						done -> send.accept(new SseSupport.SseEvent("done", done)));
			}
		});
	}

}
