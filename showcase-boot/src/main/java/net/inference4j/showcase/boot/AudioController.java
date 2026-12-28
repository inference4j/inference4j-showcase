package net.inference4j.showcase.boot;

import java.io.IOException;
import java.util.concurrent.ExecutorService;

import net.inference4j.showcase.core.audio.SpeechToTextService;
import net.inference4j.showcase.core.audio.TextToSpeechService;
import net.inference4j.showcase.core.audio.VoiceActivityService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/audio")
public class AudioController {

	private final SpeechToTextService speechToText;
	private final VoiceActivityService voiceActivity;
	private final TextToSpeechService textToSpeech;
	private final ExecutorService executor;

	public AudioController(SpeechToTextService speechToText, VoiceActivityService voiceActivity,
			TextToSpeechService textToSpeech, ExecutorService executor) {
		this.speechToText = speechToText;
		this.voiceActivity = voiceActivity;
		this.textToSpeech = textToSpeech;
		this.executor = executor;
	}

	@PostMapping("/speech-to-text")
	public SpeechToTextService.SpeechToTextResponse transcribe(@RequestParam("audio") MultipartFile file,
			@RequestParam(name = "model", defaultValue = "wav2vec2") String model) throws IOException {
		return speechToText.transcribe(file.getInputStream(), model);
	}

	@PostMapping("/voice-activity")
	public VoiceActivityService.VadResult vad(@RequestParam("audio") MultipartFile file) throws IOException {
		return voiceActivity.detect(file.getInputStream());
	}

	@GetMapping("/text-to-speech/voices")
	public TextToSpeechService.VoicesResponse voices(@RequestParam(name = "model", defaultValue = "kitten") String model) {
		return textToSpeech.voices(model);
	}

	@PostMapping(value = "/text-to-speech", produces = "audio/wav")
	public ResponseEntity<byte[]> speak(@RequestBody TextToSpeechService.SpeechRequest request) {
		return VisionController.binary(textToSpeech.speak(request));
	}

	@PostMapping(value = "/text-to-speech/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter stream(@RequestBody TextToSpeechService.SpeechRequest request) {
		textToSpeech.validateStream(request);
		return SseSupport.stream(executor, send -> textToSpeech.stream(request,
				chunk -> send.accept(new SseSupport.Event("chunk", chunk)),
				done -> send.accept(new SseSupport.Event("done", done))));
	}

}
