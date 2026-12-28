package net.inference4j.showcase.micronaut;

import java.nio.ByteBuffer;

import io.micronaut.scheduling.TaskExecutors;
import io.micronaut.scheduling.annotation.ExecuteOn;
import io.micronaut.websocket.CloseReason;
import io.micronaut.websocket.WebSocketSession;
import io.micronaut.websocket.annotation.OnClose;
import io.micronaut.websocket.annotation.OnMessage;
import io.micronaut.websocket.annotation.OnOpen;
import io.micronaut.websocket.annotation.ServerWebSocket;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketFrame;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;
import net.inference4j.showcase.core.audio.LiveTranscriptionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@ServerWebSocket("/ws/audio/live-transcription")
public class LiveTranscriptionWebSocket {

	private static final Logger log = LoggerFactory.getLogger(LiveTranscriptionWebSocket.class);

	private static final String LIVE_SESSION = "liveSession";
	private static final String SEND_LOCK = "sendLock";
	private static final int MAX_PAYLOAD_LENGTH = 512 * 1024;

	private final LiveSessionBridge service;

	public LiveTranscriptionWebSocket(LiveSessionBridge service) {
		this.service = service;
	}

	@OnOpen
	@ExecuteOn(TaskExecutors.BLOCKING)
	public void onOpen(WebSocketSession session) {
		Object lock = new Object();
		session.put(SEND_LOCK, lock);
		String model = session.getRequestParameters().get("model", String.class).orElse("small");
		String sampleRateRaw = session.getRequestParameters().get("sampleRate", String.class).orElse("16000");
		int sampleRate;
		try {
			sampleRate = Integer.parseInt(sampleRateRaw);
		}
		catch (NumberFormatException e) {
			sendJson(session, lock, LiveTranscriptionService.errorJson("Invalid sampleRate"));
			session.close(CloseReason.UNSUPPORTED_DATA);
			return;
		}
		try {
			LiveSessionBridge.Handle live = service.open(model, sampleRate,
					json -> sendJson(session, lock, json));
			session.put(LIVE_SESSION, live);
		}
		catch (BadRequestException e) {
			session.close(CloseReason.UNSUPPORTED_DATA);
		}
	}

	/**
	 * Single {@code @OnMessage} handler: Micronaut 4.10's {@code DefaultWebSocketBeanRegistry} stores only one
	 * non-pong {@code @OnMessage} handle per bean, so separate binary and text handlers would silently overwrite
	 * each other.
	 */
	@OnMessage(maxPayloadLength = MAX_PAYLOAD_LENGTH)
	@ExecuteOn(TaskExecutors.BLOCKING)
	public void onFrame(WebSocketFrame frame, WebSocketSession session) {
		try {
			LiveSessionBridge.Handle live = session.get(LIVE_SESSION, LiveSessionBridge.Handle.class).orElse(null);
			if (live == null) {
				return;
			}
			if (frame instanceof BinaryWebSocketFrame binary) {
				ByteBuf content = binary.content();
				byte[] bytes = new byte[content.readableBytes()];
				content.getBytes(content.readerIndex(), bytes);
				live.handleAudio(ByteBuffer.wrap(bytes));
			}
			else if (frame instanceof TextWebSocketFrame text) {
				live.handleText(text.text());
			}
		}
		finally {
			frame.release();
		}
	}

	@OnClose
	@ExecuteOn(TaskExecutors.BLOCKING)
	public void onClose(WebSocketSession session) {
		LiveSessionBridge.Handle live = session.get(LIVE_SESSION, LiveSessionBridge.Handle.class).orElse(null);
		session.remove(LIVE_SESSION);
		session.remove(SEND_LOCK);
		if (live != null) {
			live.close();
		}
	}

	private static void sendJson(WebSocketSession session, Object lock, String json) {
		synchronized (lock) {
			try {
				if (session.isOpen()) {
					session.sendSync(json);
				}
			}
			catch (Exception e) {
				log.debug("Could not send WebSocket message", e);
			}
		}
	}

}
