package dev.clearbay.billing;

import dev.clearbay.api.NotFoundException;
import dev.clearbay.inventory.InventoryItem;
import dev.clearbay.inventory.InventoryRepository;
import dev.clearbay.job.JobRecord;
import dev.clearbay.job.JobService;
import dev.clearbay.tenant.TenantContext;
import dev.clearbay.wave.Wave;
import dev.clearbay.wave.WaveLine;
import dev.clearbay.wave.WaveRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BillingEngine {

	private final InvoiceRepository invoices;
	private final PricingRuleRepository rules;
	private final InventoryRepository inventory;
	private final WaveRepository waves;
	private final JobService jobs;

	public BillingEngine(
			InvoiceRepository invoices,
			PricingRuleRepository rules,
			InventoryRepository inventory,
			WaveRepository waves,
			@Lazy JobService jobs) {
		this.invoices = invoices;
		this.rules = rules;
		this.inventory = inventory;
		this.waves = waves;
		this.jobs = jobs;
	}

	@Transactional
	public InvoiceView requestGenerateView(LocalDate periodStart, LocalDate periodEnd) {
		return InvoiceView.from(requestGenerate(periodStart, periodEnd));
	}

	@Transactional
	public Invoice requestGenerate(LocalDate periodStart, LocalDate periodEnd) {
		UUID tenantId = TenantContext.require();
		String key = periodStart + "|" + periodEnd;
		return invoices.findByTenantIdAndIdempotencyKey(tenantId, key).orElseGet(() -> {
			Invoice invoice = new Invoice();
			invoice.setPeriodStart(periodStart);
			invoice.setPeriodEnd(periodEnd);
			invoice.setCurrency("USD");
			invoice.setStatus("GENERATING");
			invoice.setIdempotencyKey(key);
			invoices.save(invoice);
			jobs.enqueue(JobRecord.Type.INVOICE_GENERATE, invoice.getId().toString());
			return invoice;
		});
	}

	@Transactional(readOnly = true)
	public InvoiceView getView(UUID invoiceId) {
		return InvoiceView.from(get(invoiceId));
	}

	@Transactional(readOnly = true)
	public Invoice get(UUID invoiceId) {
		return invoices.findWithLines(TenantContext.require(), invoiceId)
				.orElseThrow(() -> new NotFoundException("invoice not found"));
	}

	@Transactional
	public void processGenerate(UUID invoiceId) {
		Invoice invoice = invoices.findById(invoiceId).orElseThrow(() -> new NotFoundException("invoice not found"));
		if ("ISSUED".equals(invoice.getStatus())) {
			return;
		}
		UUID tenantId = invoice.getTenantId();
		List<PricingRule> active = rules.findByTenantIdAndActiveTrue(tenantId);
		long days = ChronoUnit.DAYS.between(invoice.getPeriodStart(), invoice.getPeriodEnd()) + 1;

		for (InventoryItem item : inventory.search(tenantId, null, null)) {
			PricingRule storage = match(active, "STORAGE", item.getSupplierCode());
			if (storage == null) {
				continue;
			}
			BigDecimal qty = BigDecimal.valueOf((long) item.getQuantity() * days);
			addLine(invoice, storage, item.getSupplierCode(), qty,
					"Storage " + item.getSku() + " x " + days + "d");
		}

		waves.findAll().stream()
				.filter(wave -> wave.getTenantId().equals(tenantId))
				.filter(wave -> wave.getStatus() == Wave.Status.RELEASED)
				.filter(wave -> wave.getReleasedAt() != null)
				.filter(wave -> {
					LocalDate released = wave.getReleasedAt().atZone(java.time.ZoneOffset.UTC).toLocalDate();
					return !released.isBefore(invoice.getPeriodStart()) && !released.isAfter(invoice.getPeriodEnd());
				})
				.forEach(wave -> {
					Wave loaded = waves.findWithLines(tenantId, wave.getWaveNumber()).orElse(wave);
					for (WaveLine line : loaded.getLines()) {
						PricingRule pick = match(active, "PICK", line.getSupplierCode());
						if (pick == null) {
							continue;
						}
						addLine(invoice, pick, line.getSupplierCode(), BigDecimal.valueOf(line.getQuantity()),
								"Pick " + line.getSku() + " wave " + wave.getWaveNumber());
					}
				});

		BigDecimal subtotal = invoice.getLines().stream()
				.map(InvoiceLine::getAmount)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
		invoice.setSubtotal(subtotal);
		invoice.setCurrency(active.isEmpty() ? "USD" : active.getFirst().getCurrency());
		int terms = active.stream().mapToInt(PricingRule::getPaymentTermsDays).max().orElse(30);
		invoice.setDueDate(invoice.getPeriodEnd().plusDays(terms));
		invoice.setStatus("ISSUED");
	}

	private PricingRule match(List<PricingRule> active, String serviceType, String supplier) {
		return active.stream()
				.filter(rule -> serviceType.equals(rule.getServiceType()))
				.filter(rule -> rule.getSupplierCode() == null || rule.getSupplierCode().equals(supplier))
				.findFirst()
				.orElse(null);
	}

	private void addLine(Invoice invoice, PricingRule rule, String supplier, BigDecimal quantity, String description) {
		InvoiceLine line = new InvoiceLine();
		line.setTenantId(invoice.getTenantId());
		line.setInvoice(invoice);
		line.setSupplierCode(supplier);
		line.setServiceType(rule.getServiceType());
		line.setDescription(description);
		line.setQuantity(quantity);
		line.setUnitRate(rule.getRate());
		line.setAmount(quantity.multiply(rule.getRate()).setScale(2, RoundingMode.HALF_UP));
		line.setCurrency(rule.getCurrency());
		invoice.getLines().add(line);
	}

	public record InvoiceView(
			UUID id,
			String status,
			LocalDate periodStart,
			LocalDate periodEnd,
			LocalDate dueDate,
			String currency,
			BigDecimal subtotal,
			List<LineView> lines) {
		public static InvoiceView from(Invoice invoice) {
			return new InvoiceView(
					invoice.getId(),
					invoice.getStatus(),
					invoice.getPeriodStart(),
					invoice.getPeriodEnd(),
					invoice.getDueDate(),
					invoice.getCurrency(),
					invoice.getSubtotal(),
					invoice.getLines().stream()
							.map(line -> new LineView(
									line.getSupplierCode(),
									line.getServiceType(),
									line.getDescription(),
									line.getQuantity(),
									line.getUnitRate(),
									line.getAmount(),
									line.getCurrency()))
							.toList());
		}
	}

	public record LineView(
			String supplier,
			String serviceType,
			String description,
			BigDecimal quantity,
			BigDecimal unitRate,
			BigDecimal amount,
			String currency) {
	}
}
