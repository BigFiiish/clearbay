package dev.clearbay.job;

import dev.clearbay.billing.BillingEngine;
import dev.clearbay.tenant.TenantContext;
import dev.clearbay.wave.WaveService;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.Session;
import org.slf4j.MDC;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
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

	public JobService(
			JobRepository jobs,
			EntityManager entityManager,
			@Lazy WaveService waves,
			@Lazy BillingEngine billing,
			@Lazy JobService self,
			@org.springframework.beans.factory.annotation.Value("${clearbay.jobs.async:true}") boolean asyncJobs) {
		this.jobs = jobs;
		this.entityManager = entityManager;
		this.waves = waves;
		this.billing = billing;
		this.self = self;
		this.asyncJobs = asyncJobs;
	}

	@Transactional
	public JobRecord enqueue(JobRecord.Type type, String payload) {
		JobRecord job = new JobRecord();
		job.setType(type);
		job.setPayload(payload);
		job.setStatus(JobRecord.Status.PENDING);
		jobs.saveAndFlush(job);
		UUID jobId = job.getId();
		if (!asyncJobs) {
			self.executeJob(jobId);
			return jobs.findById(jobId).orElse(job);
		}
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCommit() {
					self.runJob(jobId);
				}
			});
		}
		else {
			self.runJob(jobId);
		}
		return job;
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

	@Transactional
	public void executeJob(UUID jobId) {
		JobRecord job = jobs.findById(jobId).orElseThrow();
		TenantContext.set(job.getTenantId());
		MDC.put("tenantId", job.getTenantId().toString());
		MDC.put("requestId", "job-" + jobId);
		entityManager.unwrap(Session.class).enableFilter("tenantFilter").setParameter("tenantId", job.getTenantId());
		try {
			while (true) {
				job.setAttempts(job.getAttempts() + 1);
				job.setStatus(JobRecord.Status.RUNNING);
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
					return;
				}
				catch (TransientJobException ex) {
					job.setLastError(ex.getMessage());
					if (job.getAttempts() >= job.getMaxAttempts()) {
						job.setStatus(JobRecord.Status.FAILED);
						return;
					}
					job.setStatus(JobRecord.Status.PENDING);
				}
				catch (RuntimeException ex) {
					job.setLastError(ex.getMessage());
					job.setStatus(JobRecord.Status.FAILED);
					return;
				}
				finally {
					job.setUpdatedAt(Instant.now());
				}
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
