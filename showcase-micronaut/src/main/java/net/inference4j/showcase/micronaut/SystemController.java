package net.inference4j.showcase.micronaut;

import java.util.List;

import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.scheduling.TaskExecutors;
import io.micronaut.scheduling.annotation.ExecuteOn;
import net.inference4j.showcase.core.Accelerators;

@Controller("/api/system")
@ExecuteOn(TaskExecutors.BLOCKING)
@ServerTiming
public class SystemController {

	private final Accelerators accelerators;

	public SystemController(Accelerators accelerators) {
		this.accelerators = accelerators;
	}

	@Get("/accelerators")
	public List<Accelerators.Device> devices() {
		return accelerators.devices();
	}

}
