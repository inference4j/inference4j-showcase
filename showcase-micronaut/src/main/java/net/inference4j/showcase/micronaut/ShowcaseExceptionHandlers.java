package net.inference4j.showcase.micronaut;

import io.micronaut.context.annotation.Requires;
import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.annotation.Produces;
import io.micronaut.http.server.exceptions.ExceptionHandler;
import jakarta.inject.Singleton;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;
import net.inference4j.showcase.core.ShowcaseErrors.ErrorBody;
import net.inference4j.showcase.core.ShowcaseErrors.SessionExpiredException;
import net.inference4j.showcase.core.ShowcaseErrors.UnsupportedFeatureException;

public final class ShowcaseExceptionHandlers {

	private ShowcaseExceptionHandlers() {
	}

	@Produces
	@Singleton
	@Requires(classes = { BadRequestException.class, ExceptionHandler.class })
	public static class BadRequestHandler implements ExceptionHandler<BadRequestException, HttpResponse<ErrorBody>> {

		@Override
		public HttpResponse<ErrorBody> handle(HttpRequest request, BadRequestException e) {
			return HttpResponse.status(HttpStatus.BAD_REQUEST)
				.body(ErrorBody.of(HttpStatus.BAD_REQUEST.getCode(), e.getMessage()));
		}

	}

	@Produces
	@Singleton
	@Requires(classes = { SessionExpiredException.class, ExceptionHandler.class })
	public static class SessionExpiredHandler
			implements ExceptionHandler<SessionExpiredException, HttpResponse<ErrorBody>> {

		@Override
		public HttpResponse<ErrorBody> handle(HttpRequest request, SessionExpiredException e) {
			return HttpResponse.status(HttpStatus.GONE)
				.body(ErrorBody.of(HttpStatus.GONE.getCode(), e.getMessage()));
		}

	}

	@Produces
	@Singleton
	@Requires(classes = { UnsupportedFeatureException.class, ExceptionHandler.class })
	public static class UnsupportedFeatureHandler
			implements ExceptionHandler<UnsupportedFeatureException, HttpResponse<ErrorBody>> {

		@Override
		public HttpResponse<ErrorBody> handle(HttpRequest request, UnsupportedFeatureException e) {
			return HttpResponse.status(HttpStatus.NOT_IMPLEMENTED)
				.body(ErrorBody.of(HttpStatus.NOT_IMPLEMENTED.getCode(), e.getMessage()));
		}

	}

}
