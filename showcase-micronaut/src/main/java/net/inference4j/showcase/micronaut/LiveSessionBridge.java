package net.inference4j.showcase.micronaut;

import java.nio.ByteBuffer;
import java.util.function.Consumer;

import jakarta.inject.Singleton;
import net.inference4j.showcase.core.audio.LiveTranscriptionService;

/** Thin seam around {@link LiveTranscriptionService} so WebSocket tests can verify binary and text frame dispatch. */
interface LiveSessionBridge {

	Handle open(String model, int sampleRate, Consumer<String> sendJson);

	interface Handle extends AutoCloseable {

		void handleAudio(ByteBuffer pcm);

		void handleText(String text);

		@Override
		void close();

	}

	@Singleton
	final class Default implements LiveSessionBridge {

		private final LiveTranscriptionService service;

		Default(LiveTranscriptionService service) {
			this.service = service;
		}

		@Override
		public Handle open(String model, int sampleRate, Consumer<String> sendJson) {
			LiveTranscriptionService.LiveSession session = service.open(model, sampleRate, sendJson);
			return new Handle() {
				@Override
				public void handleAudio(ByteBuffer pcm) {
					session.handleAudio(pcm);
				}

				@Override
				public void handleText(String text) {
					session.handleText(text);
				}

				@Override
				public void close() {
					session.close();
				}
			};
		}

	}

}
