package dev.clearbay.api;

import dev.clearbay.billing.BillingEngine;
import dev.clearbay.security.Roles;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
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

	@PreAuthorize("hasRole('" + Roles.OPS + "')")
	@PostMapping("/generate")
	public BillingEngine.InvoiceView generate(@Valid @RequestBody GenerateRequest request) {
		if (request.periodStart().isAfter(request.periodEnd())) {
			throw new BadRequestException("periodStart must be on or before periodEnd");
		}
		return BillingEngine.InvoiceView.from(billing.requestGenerate(request.periodStart(), request.periodEnd()));
	}

	@GetMapping("/{id}")
	public BillingEngine.InvoiceView get(@PathVariable UUID id) {
		return BillingEngine.InvoiceView.from(billing.get(id));
	}

	public record GenerateRequest(
			@NotNull LocalDate periodStart,
			@NotNull LocalDate periodEnd) {
		@AssertTrue(message = "periodStart must be on or before periodEnd")
		public boolean periodIsOrdered() {
			return periodStart == null || periodEnd == null || !periodStart.isAfter(periodEnd);
		}
	}
}
