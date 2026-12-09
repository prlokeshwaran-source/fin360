package com.example.fin.controller;

import com.example.fin.model.BankAccount;
import com.example.fin.service.CustomerBankingService;
import com.example.fin.service.CashfreePaymentService;
import com.example.fin.service.CustomerFeaturesService;
import com.example.fin.service.KycService;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/customer")
public class CustomerController {
	private final CustomerBankingService banking;
	private final CashfreePaymentService payments;
	private final CustomerFeaturesService features;
	public CustomerController(CustomerBankingService banking, CashfreePaymentService payments, CustomerFeaturesService features) { this.banking = banking; this.payments = payments; this.features = features; }
	public record AccountStatusRequest(BankAccount.Status status) {}
	@GetMapping("/profile") public Object profile(@AuthenticationPrincipal String email) { return features.profile(email); }
	@PutMapping("/profile") public Object updateProfile(@AuthenticationPrincipal String email, @RequestBody KycService.ProfileRequest request) { return features.updateProfile(email, request); }

	@GetMapping("/accounts") public Object accounts(@AuthenticationPrincipal String email) { return banking.accountsFor(email); }
	@PostMapping("/accounts") public Object openAccount(@AuthenticationPrincipal String email) { return banking.openAccount(email); }
	@PatchMapping("/accounts/{id}/status") public Object accountStatus(@AuthenticationPrincipal String email,
			@PathVariable String id, @RequestBody AccountStatusRequest request) {
		return banking.changeAccountStatus(email, id, request == null ? null : request.status());
	}
	@PostMapping("/transfers") public Object transfer(@AuthenticationPrincipal String email,
			@RequestBody CustomerBankingService.TransferRequest request) { return banking.transfer(email, request); }
	@PostMapping("/payments") public Object pay(@AuthenticationPrincipal String email,
			@RequestBody CashfreePaymentService.CreatePaymentRequest request) { return payments.createOrder(email, request); }
	@PostMapping("/payments/verify") public Object verifyPayment(@AuthenticationPrincipal String email,
			@RequestBody CashfreePaymentService.CheckoutVerification request) { return payments.verifyCheckout(email, request); }
	@GetMapping("/payments") public Object payments(@AuthenticationPrincipal String email) { return payments.list(email); }
	@GetMapping("/transactions") public Object history(@AuthenticationPrincipal String email) { return banking.history(email); }
	@GetMapping(value = "/transactions/statement", produces = "text/csv")
	public ResponseEntity<byte[]> statement(@AuthenticationPrincipal String email) {
		return ResponseEntity.ok().contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
			.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=account-statement.csv")
			.body(banking.statementCsv(email));
	}
	@PostMapping("/loans") public Object applyLoan(@AuthenticationPrincipal String email,
			@RequestBody CustomerBankingService.LoanRequest request) { return banking.applyLoan(email, request); }
	@GetMapping("/loans") public Object loans(@AuthenticationPrincipal String email) { return banking.myLoans(email); }
	@GetMapping("/beneficiaries") public Object beneficiaries(@AuthenticationPrincipal String email) { return features.beneficiaries(email); }
	@PostMapping("/beneficiaries") @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
	public Object addBeneficiary(@AuthenticationPrincipal String email, @RequestBody CustomerFeaturesService.BeneficiaryRequest request) { return features.addBeneficiary(email, request); }
	@DeleteMapping("/beneficiaries/{id}") @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
	public void deleteBeneficiary(@AuthenticationPrincipal String email, @PathVariable String id) { features.deleteBeneficiary(email, id); }
	@GetMapping("/disputes") public Object disputes(@AuthenticationPrincipal String email) { return features.myDisputes(email); }
	@PostMapping("/disputes") @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
	public Object createDispute(@AuthenticationPrincipal String email, @RequestBody CustomerFeaturesService.DisputeRequest request) { return features.createDispute(email, request); }
	@GetMapping("/notifications") public Object notifications(@AuthenticationPrincipal String email) { return features.notifications(email); }
	@PatchMapping("/notifications/{id}/read") public Object markNotificationRead(@AuthenticationPrincipal String email, @PathVariable String id) { return features.markNotificationRead(email, id); }
}
