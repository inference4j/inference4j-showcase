package net.inference4j.showcase.quarkus;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;

import io.smallrye.common.annotation.Blocking;
import io.smallrye.mutiny.Multi;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.sse.OutboundSseEvent;
import jakarta.ws.rs.sse.Sse;
import net.inference4j.showcase.core.audio.SpeechToTextService;
import net.inference4j.showcase.core.audio.TextToSpeechService;
import net.inference4j.showcase.core.audio.VoiceActivityService;
import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.multipart.FileUpload;

@Path("/api/audio")
@Blocking
public class AudioResource {

	@Inject SpeechToTextService speechToText;
	@Inject VoiceActivityService voiceActivity;
	@Inject TextToSpeechService textToSpeech;
	@Inject Sse sse;

	@POST
	@Path("/speech-to-text")
	@Consumes(MediaType.MULTIPART_FORM_DATA)
	@Produces(MediaType.APPLICATION_JSON)
	public SpeechToTextService.SpeechToTextResponse transcribe(@RestForm("audio") FileUpload file,
			@RestForm("model") @DefaultValue("wav2vec2") String model) throws IOException {
		try (InputStream in = Files.newInputStream(VisionResource.requireFile(file).uploadedFile())) {
			return speechToText.transcribe(in, model);
		}
	}

	@POST
	@Path("/voice-activity")
	@Consumes(MediaType.MULTIPART_FORM_DATA)
	@Produces(MediaType.APPLICATION_JSON)
	public VoiceActivityService.VadResult vad(@RestForm("audio") FileUpload file) throws IOException {
		try (InputStream in = Files.newInputStream(VisionResource.requireFile(file).uploadedFile())) {
			return voiceActivity.detect(in);
		}
	}

	@GET
	@Path("/text-to-speech/voices")
	@Produces(MediaType.APPLICATION_JSON)
	public TextToSpeechService.VoicesResponse voices(@QueryParam("model") @DefaultValue("kitten") String model) {
		return textToSpeech.voices(model);
	}

	@POST
	@Path("/text-to-speech")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces("audio/wav")
	public Response speak(TextToSpeechService.SpeechRequest request) {
		return VisionResource.binary(textToSpeech.speak(request));
	}

	@POST
	@Path("/text-to-speech/stream")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.SERVER_SENT_EVENTS)
	public Multi<OutboundSseEvent> stream(TextToSpeechService.SpeechRequest request) {
		textToSpeech.validateStream(request);
		return SseSupport.stream(sse, send -> textToSpeech.stream(request,
				chunk -> send.accept(new SseSupport.Event("chunk", chunk)),
				done -> send.accept(new SseSupport.Event("done", done))));
	}

}
