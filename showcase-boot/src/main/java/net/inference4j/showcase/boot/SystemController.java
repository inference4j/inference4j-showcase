package net.inference4j.showcase.boot;

import java.util.List;

import net.inference4j.showcase.core.Accelerators;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SystemController {

	private final Accelerators accelerators;

	public SystemController(Accelerators accelerators) {
		this.accelerators = accelerators;
	}

	@GetMapping("/api/system/accelerators")
	public List<Accelerators.Device> devices() {
		return accelerators.devices();
	}

}
