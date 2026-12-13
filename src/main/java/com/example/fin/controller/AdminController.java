package com.example.fin.controller;

import com.example.fin.model.BankAccount;
import com.example.fin.model.User;
import com.example.fin.service.AdminService;
import com.example.fin.dto.RegisterRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
	private final AdminService admin;
	public AdminController(AdminService admin) { this.admin = admin; }
	public record UserUpdate(User.Role role, Boolean enabled, Boolean faceAuthEnabled) {}
	public record CreateUser(@jakarta.validation.Valid RegisterRequest user, @NotNull User.Role role) {}
	public record AccountUpdate(@NotNull BankAccount.Status status) {}
	@GetMapping("/users") public Object users() { return admin.users(); }
	@PostMapping("/users") public Object createUser(@Valid @RequestBody CreateUser request, @AuthenticationPrincipal String actor) {
		return admin.createUser(request.user(), request.role(), actor);
	}
	@PatchMapping("/users/{id}") public Object updateUser(@PathVariable String id, @RequestBody UserUpdate request, @AuthenticationPrincipal String actor) {
		return admin.updateUser(id, request.role(), request.enabled(), request.faceAuthEnabled(), actor);
	}
	@GetMapping("/accounts") public Object accounts() { return admin.accounts(); }
	@PatchMapping("/accounts/{id}") public Object updateAccount(@PathVariable String id, @Valid @RequestBody AccountUpdate request, @AuthenticationPrincipal String actor) {
		return admin.updateAccount(id, request.status(), actor);
	}
	@GetMapping("/transactions") public Object transactions() { return admin.transactions(); }
	@GetMapping("/fraud-alerts") public Object fraudAlerts() { return admin.fraudAlerts(); }
	@GetMapping("/fraud") public Object fraud() { return admin.fraudAlerts(); }
	@GetMapping("/fraud-alerts/analysis") public Object analyzeFraudAlerts() { return admin.analyzeFraudAlerts(); }
	@GetMapping("/fraud/analysis") public Object analyzeFraud() { return admin.analyzeFraudAlerts(); }
	@GetMapping("/reports/summary") public Object report() { return admin.report(); }
	@GetMapping("/reports") public Object reports() { return admin.report(); }
	@GetMapping("/reports/ai-summary") public Object aiSummary() { return admin.summarizeAuditActivity(); }
	@GetMapping("/reports/audit") public Object audit(@AuthenticationPrincipal String actor) { admin.recordAuditView(actor); return admin.auditEvents(); }
	@GetMapping("/audit") public Object auditLog(@AuthenticationPrincipal String actor) { admin.recordAuditView(actor); return admin.auditEvents(); }
	@GetMapping("/face-auth-events") public Object faceAuthEvents() { return admin.faceAuthEvents(); }
}
