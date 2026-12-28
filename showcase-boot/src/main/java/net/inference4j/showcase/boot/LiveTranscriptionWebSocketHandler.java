package net.inference4j.showcase.boot;

import java.io.IOException;
import java.net.URI;
import java.util.Map;

import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;
import net.inference4j.showcase.core.audio.LiveTranscriptionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.server.standard.ServletServerContainerFactoryBean;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class LiveTranscriptionWebSocketHandler extends AbstractWebSocketHandler {

	private static final Logger log = LoggerFactory.getLogger(LiveTranscriptionWebSocketHandler.class);

	private static final String LIVE_SESSION = "liveSession";

	private final LiveTranscriptionService service;

	public LiveTranscriptionWebSocketHandler(LiveTranscriptionService service) {
		this.service = service;
	}

	@Override
	public void afterConnectionEstablished(WebSocketSession rawSession) throws Exception {
		WebSocketSession session = new ConcurrentWebSocketSessionDecorator(rawSession, 5_000, 1 << 20);
		URI uri = rawSession.getUri();
		Map<String, String> query = uri == null ? Map.of()
				: UriComponentsBuilder.fromUri(uri).build().getQueryParams().toSingleValueMap();
		String model = query.getOrDefault("model", "small");
		int sampleRate;
		try {
			sampleRate = Integer.parseInt(query.getOrDefault("sampleRate", "16000"));
		}
		catch (NumberFormatException e) {
			sendJson(session, LiveTranscriptionService.errorJson("Invalid sampleRate"));
			rawSession.close(CloseStatus.BAD_DATA);
			return;
		}
		try {
			LiveTranscriptionService.LiveSession live = service.open(model, sampleRate, json -> sendJson(session, json));
			rawSession.getAttributes().put(LIVE_SESSION, live);
		}
		catch (BadRequestException e) {
			rawSession.close(CloseStatus.BAD_DATA);
		}
	}

	@Override
	protected void handleBinaryMessage(WebSocketSession rawSession, BinaryMessage message) {
		var live = (LiveTranscriptionService.LiveSession) rawSession.getAttributes().get(LIVE_SESSION);
		if (live != null) {
			live.handleAudio(message.getPayload());
		}
	}

	@Override
	protected void handleTextMessage(WebSocketSession rawSession, TextMessage message) {
		var live = (LiveTranscriptionService.LiveSession) rawSession.getAttributes().get(LIVE_SESSION);
		if (live != null) {
			live.handleText(message.getPayload());
		}
	}

	@Override
	public void afterConnectionClosed(WebSocketSession rawSession, CloseStatus status) {
		var live = (LiveTranscriptionService.LiveSession) rawSession.getAttributes().remove(LIVE_SESSION);
		if (live != null) {
			live.close();
		}
	}

	private static void sendJson(WebSocketSession session, String json) {
		try {
			if (session.isOpen()) {
				session.sendMessage(new TextMessage(json));
			}
		}
		catch (IOException e) {
			log.debug("Could not send WebSocket message", e);
		}
	}

	@Configuration
	@EnableWebSocket
	static class Config implements WebSocketConfigurer {

		private final LiveTranscriptionWebSocketHandler handler;

		Config(LiveTranscriptionWebSocketHandler handler) {
			this.handler = handler;
		}

		@Override
		public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
			registry.addHandler(handler, "/ws/audio/live-transcription");
		}

		@Bean
		ServletServerContainerFactoryBean webSocketContainer() {
			var container = new ServletServerContainerFactoryBean();
			container.setMaxBinaryMessageBufferSize(512 * 1024);
			container.setMaxTextMessageBufferSize(64 * 1024);
			container.setMaxSessionIdleTimeout(10 * 60 * 1000L);
			return container;
		}

	}

}
