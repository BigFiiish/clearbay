package dev.clearbay.job;

import dev.clearbay.billing.BillingEngine;
import dev.clearbay.tenant.TenantContext;
import dev.clearbay.wave.WaveService;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.Session;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class JobService {

	private final JobRepository jobs;
	private final EntityManager entityManager;
	private final WaveService waves;
	private final BillingEngine billing;
	private final JobService self;
	private final boolean asyncJobs;
	private final Duration retryBackoff;

	public JobService(
			JobRepository jobs,
			EntityManager entityManager,
			@Lazy WaveService waves,
			@Lazy BillingEngine billing,
			@Lazy JobService self,
			@Value("${clearbay.jobs.async:true}") boolean asyncJobs,
			@Value("${clearbay.jobs.retry-backoff:PT0.2S}") Duration retryBackoff) {
		this.jobs = jobs;
		this.entityManager = entityManager;
		this.waves = waves;
		this.billing = billing;
		this.self = self;
		this.asyncJobs = asyncJobs;
		this.retryBackoff = retryBackoff;
	}

	@Transactional
	public JobRecord enqueue(JobRecord.Type type, String payload) {
		JobRecord job = new JobRecord();
		job.setType(type);
		job.setPayload(payload);
		job.setStatus(JobRecord.Status.PENDING);
		job.setNextAttemptAt(Instant.now());
		jobs.saveAndFlush(job);
		UUID jobId = job.getId();
		Runnable start = () -> {
			if (asyncJobs) {
				self.runJob(jobId);
			}
			else {
				drain(jobId);
			}
		};
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCommit() {
					start.run();
				}
			});
		}
		else {
			start.run();
		}
		return job;
	}

	@Transactional(readOnly = true)
	public void runDueJobs() {
		for (UUID jobId : jobs.findDueIds(JobRecord.Status.PENDING, Instant.now())) {
			self.runJob(jobId);
		}
	}

	private void drain(UUID jobId) {
		for (int i = 0; i < 8; i++) {
			JobRecord current = jobs.findById(jobId).orElseThrow();
			if (current.getStatus() != JobRecord.Status.PENDING) {
				return;
			}
			if (current.getNextAttemptAt().isAfter(Instant.now())) {
				return;
			}
			self.executeJob(jobId);
		}
	}

	@Transactional(readOnly = true)
	public JobRecord get(UUID id) {
		return jobs.findById(id).orElseThrow(() -> new dev.clearbay.api.NotFoundException("job not found"));
	}

	@Transactional(readOnly = true)
	public Optional<JobRecord> findLatest(UUID tenantId, JobRecord.Type type, String payload) {
		return jobs.findFirstByTenantIdAndTypeAndPayloadOrderByCreatedAtDesc(tenantId, type, payload);
	}

	@Async
	public void runJob(UUID jobId) {
		self.executeJob(jobId);
	}

	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void executeJob(UUID jobId) {
		int claimed = jobs.claim(jobId, JobRecord.Status.RUNNING, JobRecord.Status.PENDING, Instant.now());
		if (claimed == 0) {
			return;
		}
		JobRecord job = jobs.findById(jobId).orElseThrow();
		TenantContext.set(job.getTenantId());
		MDC.put("tenantId", job.getTenantId().toString());
		MDC.put("requestId", "job-" + jobId);
		entityManager.unwrap(Session.class).enableFilter("tenantFilter").setParameter("tenantId", job.getTenantId());
		try {
			job.setAttempts(job.getAttempts() + 1);
			job.setUpdatedAt(Instant.now());
			try {
				switch (job.getType()) {
					case WAVE_RELEASE -> waves.processRelease(UUID.fromString(job.getPayload()));
					case INVOICE_GENERATE -> billing.processGenerate(UUID.fromString(job.getPayload()));
					case DEMO_RETRY -> {
						if (job.getAttempts() < 3) {
							throw new TransientJobException("simulated flake");
						}
					}
				}
				job.setStatus(JobRecord.Status.SUCCEEDED);
				job.setLastError(null);
			}
			catch (TransientJobException ex) {
				job.setLastError(ex.getMessage());
				if (job.getAttempts() >= job.getMaxAttempts()) {
					job.setStatus(JobRecord.Status.FAILED);
				}
				else {
					job.setStatus(JobRecord.Status.PENDING);
					job.setNextAttemptAt(Instant.now().plus(retryBackoff.multipliedBy(Math.max(1, job.getAttempts()))));
				}
			}
			catch (RuntimeException ex) {
				job.setLastError(ex.getMessage());
				job.setStatus(JobRecord.Status.FAILED);
			}
			finally {
				job.setUpdatedAt(Instant.now());
			}
		}
		finally {
			TenantContext.clear();
			MDC.remove("tenantId");
			MDC.remove("requestId");
		}
	}

	public record JobView(UUID id, String type, String status, int attempts, String lastError) {
		public static JobView from(JobRecord job) {
			return new JobView(job.getId(), job.getType().name(), job.getStatus().name(), job.getAttempts(), job.getLastError());
		}
	}
}
