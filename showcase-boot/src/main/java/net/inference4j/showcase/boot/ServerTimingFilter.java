package net.inference4j.showcase.boot;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import net.inference4j.showcase.core.InferenceTimer;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/** Opens an {@link InferenceTimer} request scope per HTTP request and attaches {@code Server-Timing}. */
@Component
public class ServerTimingFilter extends OncePerRequestFilter {

	private final InferenceTimer timer;

	public ServerTimingFilter(InferenceTimer timer) {
		this.timer = timer;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		try (InferenceTimer.RequestScope ignored = timer.openRequestScope()) {
			chain.doFilter(request, response);
		}
	}

	@ControllerAdvice
	static class Advice implements ResponseBodyAdvice<Object> {

		@Override
		public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
			return true;
		}

		@Override
		public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType contentType,
				Class<? extends HttpMessageConverter<?>> converterType, ServerHttpRequest request,
				ServerHttpResponse response) {
			String header = InferenceTimer.serverTimingHeader();
			if (header != null) {
				response.getHeaders().add("Server-Timing", header);
			}
			return body;
		}

	}

}
