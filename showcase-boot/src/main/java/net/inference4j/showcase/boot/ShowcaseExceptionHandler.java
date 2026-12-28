package net.inference4j.showcase.boot;

import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;
import net.inference4j.showcase.core.ShowcaseErrors.ErrorBody;
import net.inference4j.showcase.core.ShowcaseErrors.SessionExpiredException;
import net.inference4j.showcase.core.ShowcaseErrors.UnsupportedFeatureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ShowcaseExceptionHandler {

	@ExceptionHandler(BadRequestException.class)
	ResponseEntity<ErrorBody> badRequest(BadRequestException e) {
		return ResponseEntity.status(HttpStatus.BAD_REQUEST)
			.body(ErrorBody.of(HttpStatus.BAD_REQUEST.value(), e.getMessage()));
	}

	@ExceptionHandler(SessionExpiredException.class)
	ResponseEntity<ErrorBody> expired(SessionExpiredException e) {
		return ResponseEntity.status(HttpStatus.GONE)
			.body(ErrorBody.of(HttpStatus.GONE.value(), e.getMessage()));
	}

	@ExceptionHandler(UnsupportedFeatureException.class)
	ResponseEntity<ErrorBody> unsupported(UnsupportedFeatureException e) {
		return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED)
			.body(ErrorBody.of(HttpStatus.NOT_IMPLEMENTED.value(), e.getMessage()));
	}

}
