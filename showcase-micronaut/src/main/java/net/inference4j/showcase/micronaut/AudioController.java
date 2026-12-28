package net.inference4j.showcase.micronaut;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;

import io.micronaut.core.annotation.Nullable;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.MediaType;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.Part;
import io.micronaut.http.annotation.Post;
import io.micronaut.http.annotation.Produces;
import io.micronaut.http.annotation.QueryValue;
import io.micronaut.http.multipart.CompletedFileUpload;
import io.micronaut.http.sse.Event;
import io.micronaut.scheduling.TaskExecutors;
import io.micronaut.scheduling.annotation.ExecuteOn;
import jakarta.inject.Named;
import net.inference4j.showcase.core.audio.SpeechToTextService;
import net.inference4j.showcase.core.audio.TextToSpeechService;
import net.inference4j.showcase.core.audio.VoiceActivityService;
import org.reactivestreams.Publisher;

@Controller("/api/audio")
@ExecuteOn(TaskExecutors.BLOCKING)
@ServerTiming
public class AudioController {

	private final SpeechToTextService speechToText;
	private final VoiceActivityService voiceActivity;
	private final TextToSpeechService textToSpeech;
	private final ExecutorService executor;

	public AudioController(SpeechToTextService speechToText, VoiceActivityService voiceActivity,
			TextToSpeechService textToSpeech, @Named("showcase-sse") ExecutorService executor) {
		this.speechToText = speechToText;
		this.voiceActivity = voiceActivity;
		this.textToSpeech = textToSpeech;
		this.executor = executor;
	}

	@Post(value = "/speech-to-text", consumes = MediaType.MULTIPART_FORM_DATA)
	public SpeechToTextService.SpeechToTextResponse transcribe(@Part("audio") CompletedFileUpload file,
			@Nullable @Part("model") String model) throws IOException {
		try (InputStream in = file.getInputStream()) {
			return speechToText.transcribe(in, model != null ? model : "wav2vec2");
		}
	}

	@Post(value = "/voice-activity", consumes = MediaType.MULTIPART_FORM_DATA)
	public VoiceActivityService.VadResult vad(@Part("audio") CompletedFileUpload file) throws IOException {
		try (InputStream in = file.getInputStream()) {
			return voiceActivity.detect(in);
		}
	}

	@Get("/text-to-speech/voices")
	public TextToSpeechService.VoicesResponse voices(@QueryValue(defaultValue = "kitten") String model) {
		return textToSpeech.voices(model);
	}

	@Post("/text-to-speech")
	@Produces("audio/wav")
	public HttpResponse<byte[]> speak(@Body TextToSpeechService.SpeechRequest request) {
		return VisionController.binary(textToSpeech.speak(request));
	}

	@Post("/text-to-speech/stream")
	@Produces(MediaType.TEXT_EVENT_STREAM)
	public Publisher<Event<Object>> stream(@Body TextToSpeechService.SpeechRequest request) {
		textToSpeech.validateStream(request);
		return SseSupport.stream(executor, send -> textToSpeech.stream(request,
				chunk -> send.accept(new SseSupport.SseEvent("chunk", chunk)),
				done -> send.accept(new SseSupport.SseEvent("done", done))));
	}

}
