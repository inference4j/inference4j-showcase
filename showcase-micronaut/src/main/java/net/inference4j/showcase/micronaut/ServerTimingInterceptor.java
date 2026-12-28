package net.inference4j.showcase.micronaut;

import io.micronaut.aop.InterceptorBean;
import io.micronaut.aop.MethodInterceptor;
import io.micronaut.aop.MethodInvocationContext;
import io.micronaut.http.context.ServerRequestContext;
import jakarta.inject.Singleton;
import net.inference4j.showcase.core.InferenceTimer;

/**
 * Captures thread-local {@link InferenceTimer} timings on the same blocking thread that invokes the controller
 * method and stores the formatted header on the current HTTP request for {@link ServerTimingResponseFilter}.
 */
@Singleton
@InterceptorBean(ServerTiming.class)
public class ServerTimingInterceptor implements MethodInterceptor<Object, Object> {

	static final String SERVER_TIMING_ATTR = ServerTimingInterceptor.class.getName() + ".header";

	private final InferenceTimer timer;

	public ServerTimingInterceptor(InferenceTimer timer) {
		this.timer = timer;
	}

	@Override
	public Object intercept(MethodInvocationContext<Object, Object> context) {
		try (InferenceTimer.RequestScope ignored = timer.openRequestScope()) {
			try {
				return context.proceed();
			}
			finally {
				String header = InferenceTimer.serverTimingHeader();
				if (header != null) {
					ServerRequestContext.currentRequest()
						.ifPresent(req -> req.setAttribute(SERVER_TIMING_ATTR, header));
				}
			}
		}
	}

}
