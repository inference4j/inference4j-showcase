package net.inference4j.showcase.core;

/**
 * Framework-agnostic error types and shared JSON error body ({@code detail} for RFC 9457 / {@code rerank.js},
 * {@code message} for {@code speech.js} and generic clients).
 */
public final class ShowcaseErrors {

	private ShowcaseErrors() {
	}

	public record ErrorBody(int status, String detail, String message) {

		public static ErrorBody of(int status, String message) {
			String text = message == null ? "" : message;
			return new ErrorBody(status, text, text);
		}

	}

	public static class BadRequestException extends RuntimeException {

		public BadRequestException(String message) {
			super(message);
		}

		public BadRequestException(String message, Throwable cause) {
			super(message, cause);
		}

	}

	public static class SessionExpiredException extends RuntimeException {

		public SessionExpiredException(String message) {
			super(message);
		}

	}

	public static class UnsupportedFeatureException extends RuntimeException {

		public UnsupportedFeatureException(String message) {
			super(message);
		}

	}

	/** Canonical JSON payload for SSE {@code token} events, immune to {@code data:} whitespace and newlines. */
	public record TokenEvent(String text) {
	}

}
