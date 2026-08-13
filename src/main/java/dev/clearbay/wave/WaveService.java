package dev.clearbay.wave;

import dev.clearbay.api.ConflictException;
import dev.clearbay.api.NotFoundException;
import dev.clearbay.inventory.InventoryItem;
import dev.clearbay.inventory.InventoryRepository;
import dev.clearbay.inventory.InventorySearchService;
import dev.clearbay.job.JobRecord;
import dev.clearbay.job.JobService;
import dev.clearbay.tenant.TenantContext;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WaveService {

	private final WaveRepository waves;
	private final InventoryRepository inventory;
	private final InventorySearchService inventorySearch;
	private final JobService jobs;

	public WaveService(
			WaveRepository waves,
			InventoryRepository inventory,
			InventorySearchService inventorySearch,
			@Lazy JobService jobs) {
		this.waves = waves;
		this.inventory = inventory;
		this.inventorySearch = inventorySearch;
		this.jobs = jobs;
	}

	@Transactional(readOnly = true)
	public WaveView getView(String waveNumber) {
		return WaveView.from(get(waveNumber));
	}

	@Transactional(readOnly = true)
	public Wave get(String waveNumber) {
		return waves.findWithLines(TenantContext.require(), waveNumber)
				.orElseThrow(() -> new NotFoundException("wave not found"));
	}

	@Transactional
	public JobRecord requestRelease(String waveNumber) {
		Wave wave = get(waveNumber);
		if (wave.getStatus() == Wave.Status.RELEASED) {
			return jobs.findLatest(TenantContext.require(), JobRecord.Type.WAVE_RELEASE, wave.getId().toString())
					.orElseThrow(() -> new ConflictException("wave already released"));
		}
		if (wave.getStatus() == Wave.Status.RELEASING) {
			return jobs.findLatest(TenantContext.require(), JobRecord.Type.WAVE_RELEASE, wave.getId().toString())
					.orElseThrow(() -> new ConflictException("wave release already running"));
		}
		wave.setStatus(Wave.Status.RELEASING);
		return jobs.enqueue(JobRecord.Type.WAVE_RELEASE, wave.getId().toString());
	}

	@Transactional
	public void processRelease(UUID waveId) {
		Wave wave = waves.findById(waveId).orElseThrow(() -> new NotFoundException("wave not found"));
		if (wave.getStatus() == Wave.Status.RELEASED) {
			return;
		}
		Wave loaded = waves.findWithLines(wave.getTenantId(), wave.getWaveNumber())
				.orElseThrow(() -> new NotFoundException("wave not found"));
		for (WaveLine line : loaded.getLines()) {
			InventoryItem item = inventory.findByTenantIdAndSku(loaded.getTenantId(), line.getSku()).stream()
					.findFirst()
					.orElseThrow(() -> new ConflictException("sku not in inventory: " + line.getSku()));
			if (item.available() < line.getQuantity()) {
				throw new ConflictException("insufficient inventory for " + line.getSku());
			}
			item.setReserved(item.getReserved() + line.getQuantity());
		}
		loaded.setStatus(Wave.Status.RELEASED);
		loaded.setReleasedAt(Instant.now());
		inventorySearch.evictCurrentTenant();
	}

	public record WaveView(String waveNumber, String status, Instant releasedAt, int lineCount) {
		public static WaveView from(Wave wave) {
			return new WaveView(wave.getWaveNumber(), wave.getStatus().name(), wave.getReleasedAt(), wave.getLines().size());
		}
	}
}
