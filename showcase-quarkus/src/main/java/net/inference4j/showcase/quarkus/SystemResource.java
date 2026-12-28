package net.inference4j.showcase.quarkus;

import java.util.List;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import net.inference4j.showcase.core.Accelerators;

@Path("/api/system/accelerators")
@Produces(MediaType.APPLICATION_JSON)
public class SystemResource {

	@Inject
	Accelerators accelerators;

	@GET
	public List<Accelerators.Device> devices() {
		return accelerators.devices();
	}

}
