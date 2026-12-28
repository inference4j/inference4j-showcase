package net.inference4j.showcase.micronaut;

import io.micronaut.http.HttpRequest;
import io.micronaut.http.MutableHttpResponse;
import io.micronaut.http.annotation.ResponseFilter;
import io.micronaut.http.annotation.ServerFilter;

/** Copies the {@code Server-Timing} header recorded by {@link ServerTimingInterceptor} onto the HTTP response. */
@ServerFilter("/api/**")
public class ServerTimingResponseFilter {

	@ResponseFilter
	public void addHeader(HttpRequest<?> request, MutableHttpResponse<?> response) {
		request.getAttribute(ServerTimingInterceptor.SERVER_TIMING_ATTR, String.class)
			.ifPresent(header -> response.getHeaders().add("Server-Timing", header));
	}

}
