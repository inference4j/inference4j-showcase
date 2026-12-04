package net.inference4j.showcase;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * Adds a {@code Server-Timing} header with the inference calls {@link InferenceTimer} timed during the request, for
 * example {@code Server-Timing: sentiment;dur=41.7;desc="distilbert-sentiment"}. Browser developer tools show it in
 * the request's timing tab. Streamed responses (SSE) and WebSocket messages have no such header: their headers are
 * sent before inference starts.
 */
@ControllerAdvice
class ServerTimingAdvice implements ResponseBodyAdvice<Object> {

	@Override
	public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
		return true;
	}

	@Override
	@SuppressWarnings("unchecked")
	public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType contentType,
			Class<? extends HttpMessageConverter<?>> converterType, ServerHttpRequest request,
			ServerHttpResponse response) {
		if (request instanceof ServletServerHttpRequest servlet) {
			var timings = (List<InferenceTimer.Timing>) servlet.getServletRequest()
				.getAttribute(InferenceTimer.TIMINGS_ATTRIBUTE);
			if (timings != null && !timings.isEmpty()) {
				response.getHeaders().add("Server-Timing", header(timings));
			}
		}
		return body;
	}

	static String header(List<InferenceTimer.Timing> timings) {
		return timings.stream()
			.map(t -> t.task() + ";dur=" + InferenceTimer.millis(t.nanos()) + ";desc=\""
					+ t.model().replace("\\", "\\\\").replace("\"", "\\\"") + "\"")
			.collect(Collectors.joining(", "));
	}

}
