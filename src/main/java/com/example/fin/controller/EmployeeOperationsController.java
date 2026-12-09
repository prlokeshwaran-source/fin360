package com.example.fin.controller;

import com.example.fin.service.CustomerFeaturesService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/employee")
public class EmployeeOperationsController {
	private final CustomerFeaturesService features;
	public EmployeeOperationsController(CustomerFeaturesService features) { this.features = features; }
	@GetMapping("/disputes") public Object disputes() { return features.allDisputes(); }
	@PatchMapping("/disputes/{id}/decision")
	public Object decideDispute(@PathVariable String id, @RequestBody CustomerFeaturesService.DisputeDecision request,
			@AuthenticationPrincipal String employee) { return features.decideDispute(id, request, employee); }
	@GetMapping("/transactions/investigations") public Object investigations() { return features.investigations(); }
	@PatchMapping("/transactions/{id}/investigation")
	public Object investigate(@PathVariable String id, @RequestBody CustomerFeaturesService.TransactionInvestigation request,
			@AuthenticationPrincipal String employee) { return features.investigate(id, request, employee); }
}
