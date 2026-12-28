package net.inference4j.showcase.boot;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.concurrent.ExecutorService;

import net.inference4j.showcase.core.GenaiGateway;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/genai")
public class GenaiController {

	public record GenerateRequest(String prompt, String model) {
	}

	private final GenaiGateway genai;
	private final ExecutorService executor;

	public GenaiController(GenaiGateway genai, ExecutorService executor) {
		this.genai = genai;
		this.executor = executor;
	}

	@PostMapping(value = "/text-generation", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter generateText(@RequestBody GenerateRequest request) {
		String model = request == null ? null : request.model();
		String prompt = request == null ? "" : request.prompt();
		genai.validateTextGeneration(model);
		return SseSupport.stream(executor, send -> genai.generateText(model, prompt,
				token -> send.accept(new SseSupport.Event("token", token)),
				done -> send.accept(new SseSupport.Event("done", done))));
	}

	@PostMapping(value = "/vision-language", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter generateVisionLanguage(@RequestParam("image") MultipartFile file,
			@RequestParam("prompt") String prompt,
			@RequestParam(value = "model", defaultValue = "phi3-vision") String model) throws IOException {
		genai.validateVisionLanguage(file.getSize(), prompt, model);
		byte[] bytes = file.getBytes();
		String filename = file.getOriginalFilename();
		return SseSupport.stream(executor, send -> {
			try (var in = new ByteArrayInputStream(bytes)) {
				genai.generateVisionLanguage(in, filename, prompt, model,
						token -> send.accept(new SseSupport.Event("token", token)),
						done -> send.accept(new SseSupport.Event("done", done)));
			}
		});
	}

}
