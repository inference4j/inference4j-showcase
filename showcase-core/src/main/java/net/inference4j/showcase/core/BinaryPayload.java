package net.inference4j.showcase.core;

import java.util.Map;

/** Binary response payload (PNG/WAV/file) with content type and custom HTTP headers. */
public record BinaryPayload(byte[] bytes, String contentType, Map<String, String> headers) {

	public BinaryPayload(byte[] bytes, String contentType) {
		this(bytes, contentType, Map.of());
	}

}
