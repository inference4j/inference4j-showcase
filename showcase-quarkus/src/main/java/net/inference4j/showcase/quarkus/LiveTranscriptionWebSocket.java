package net.inference4j.showcase.quarkus;

import java.net.URLDecoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import io.quarkus.websockets.next.CloseReason;
import io.quarkus.websockets.next.OnBinaryMessage;
import io.quarkus.websockets.next.OnClose;
import io.quarkus.websockets.next.OnOpen;
import io.quarkus.websockets.next.OnTextMessage;
import io.quarkus.websockets.next.WebSocket;
import io.quarkus.websockets.next.WebSocketConnection;
import io.smallrye.common.annotation.Blocking;
import jakarta.inject.Inject;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;
import net.inference4j.showcase.core.audio.LiveTranscriptionService;

@WebSocket(path = "/ws/audio/live-transcription")
public class LiveTranscriptionWebSocket {

	@Inject LiveTranscriptionService service;
	@Inject WebSocketConnection connection;

	private volatile LiveTranscriptionService.LiveSession session;

	@OnOpen
	@Blocking
	public void onOpen() {
		Map<String, String> query = parseQuery(connection.handshakeRequest().query());
		String model = query.getOrDefault("model", "small");
		int sampleRate;
		try {
			sampleRate = Integer.parseInt(query.getOrDefault("sampleRate", "16000"));
		}
		catch (NumberFormatException e) {
			connection.sendTextAndAwait(LiveTranscriptionService.errorJson("Invalid sampleRate"));
			connection.closeAndAwait(new CloseReason(1003, "Invalid sampleRate"));
			return;
		}
		try {
			this.session = service.open(model, sampleRate, json -> connection.sendTextAndAwait(json));
		}
		catch (BadRequestException e) {
			connection.closeAndAwait(new CloseReason(1003, e.getMessage()));
		}
	}

	@OnBinaryMessage
	@Blocking
	public void onBinary(byte[] payload) {
		if (session != null) {
			session.handleAudio(ByteBuffer.wrap(payload));
		}
	}

	@OnTextMessage
	@Blocking
	public void onText(String text) {
		if (session != null) {
			session.handleText(text);
		}
	}

	@OnClose
	public void onClose() {
		if (session != null) {
			session.close();
			session = null;
		}
	}

	private static Map<String, String> parseQuery(String query) {
		Map<String, String> map = new HashMap<>();
		if (query == null || query.isBlank()) {
			return map;
		}
		for (String pair : query.split("&")) {
			int idx = pair.indexOf('=');
			if (idx > 0) {
				String key = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
				String val = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
				map.put(key, val);
			}
		}
		return map;
	}

}
