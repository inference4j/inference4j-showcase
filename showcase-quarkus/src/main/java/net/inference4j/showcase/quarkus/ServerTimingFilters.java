package net.inference4j.showcase.quarkus;

import jakarta.inject.Inject;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerResponseContext;
import net.inference4j.showcase.core.InferenceTimer;
import org.jboss.resteasy.reactive.server.ServerRequestFilter;
import org.jboss.resteasy.reactive.server.ServerResponseFilter;

/**
 * Opens an {@link InferenceTimer} request scope on the worker thread and copies {@code Server-Timing} onto the
 * response before closing the scope.
 */
public class ServerTimingFilters {

	private static final String SCOPE_PROP = ServerTimingFilters.class.getName() + ".scope";

	@Inject
	InferenceTimer timer;

	@ServerRequestFilter
	public void openScope(ContainerRequestContext request) {
		request.setProperty(SCOPE_PROP, timer.openRequestScope());
	}

	@ServerResponseFilter
	public void closeScope(ContainerRequestContext request, ContainerResponseContext response) {
		Object attr = request.getProperty(SCOPE_PROP);
		if (attr instanceof InferenceTimer.RequestScope scope) {
			try {
				String header = InferenceTimer.serverTimingHeader();
				if (header != null) {
					response.getHeaders().add("Server-Timing", header);
				}
			}
			finally {
				scope.close();
				request.removeProperty(SCOPE_PROP);
			}
		}
	}

}
