package dev.clearbay.job;

import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Profile("!test")
public class JobPoller {

	private final JobService jobs;

	public JobPoller(JobService jobs) {
		this.jobs = jobs;
	}

	@Scheduled(fixedDelayString = "${clearbay.jobs.poll-ms:200}")
	public void poll() {
		jobs.runDueJobs();
	}
}
