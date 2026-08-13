package dev.clearbay.api;

import dev.clearbay.job.JobRecord;
import dev.clearbay.job.JobService;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/jobs")
public class JobController {

	private final JobService jobs;

	public JobController(JobService jobs) {
		this.jobs = jobs;
	}

	@GetMapping("/{id}")
	public JobService.JobView get(@PathVariable UUID id) {
		return JobService.JobView.from(jobs.get(id));
	}

	@PostMapping("/retry-demo")
	public JobService.JobView retryDemo() {
		return JobService.JobView.from(jobs.enqueue(JobRecord.Type.DEMO_RETRY, "ping"));
	}
}
