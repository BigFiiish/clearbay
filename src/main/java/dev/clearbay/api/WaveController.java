package dev.clearbay.api;

import dev.clearbay.job.JobService;
import dev.clearbay.security.Roles;
import dev.clearbay.wave.WaveService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/waves")
public class WaveController {

	private final WaveService waves;

	public WaveController(WaveService waves) {
		this.waves = waves;
	}

	@GetMapping("/{waveNumber}")
	public WaveService.WaveView get(@PathVariable String waveNumber) {
		return WaveService.WaveView.from(waves.get(waveNumber));
	}

	@PreAuthorize("hasRole('" + Roles.OPS + "')")
	@PostMapping("/{waveNumber}/release")
	public JobService.JobView release(@PathVariable String waveNumber) {
		return JobService.JobView.from(waves.requestRelease(waveNumber));
	}
}
