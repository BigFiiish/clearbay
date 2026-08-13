package dev.clearbay.api;

import dev.clearbay.billing.BillingEngine;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/invoices")
public class InvoiceController {

	private final BillingEngine billing;

	public InvoiceController(BillingEngine billing) {
		this.billing = billing;
	}

	@PostMapping("/generate")
	public BillingEngine.InvoiceView generate(@RequestBody GenerateRequest request) {
		return BillingEngine.InvoiceView.from(billing.requestGenerate(request.periodStart(), request.periodEnd()));
	}

	@GetMapping("/{id}")
	public BillingEngine.InvoiceView get(@PathVariable UUID id) {
		return BillingEngine.InvoiceView.from(billing.get(id));
	}

	public record GenerateRequest(LocalDate periodStart, LocalDate periodEnd) {
	}
}
