package net.inference4j.showcase.quarkus;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;
import net.inference4j.showcase.core.ShowcaseErrors.ErrorBody;
import net.inference4j.showcase.core.ShowcaseErrors.SessionExpiredException;
import net.inference4j.showcase.core.ShowcaseErrors.UnsupportedFeatureException;
import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

public class ShowcaseExceptionMappers {

	@ServerExceptionMapper
	public Response badRequest(BadRequestException e) {
		return Response.status(Response.Status.BAD_REQUEST)
			.type(MediaType.APPLICATION_JSON)
			.entity(ErrorBody.of(400, e.getMessage()))
			.build();
	}

	@ServerExceptionMapper
	public Response expired(SessionExpiredException e) {
		return Response.status(Response.Status.GONE)
			.type(MediaType.APPLICATION_JSON)
			.entity(ErrorBody.of(410, e.getMessage()))
			.build();
	}

	@ServerExceptionMapper
	public Response unsupported(UnsupportedFeatureException e) {
		return Response.status(Response.Status.NOT_IMPLEMENTED)
			.type(MediaType.APPLICATION_JSON)
			.entity(ErrorBody.of(501, e.getMessage()))
			.build();
	}

}
