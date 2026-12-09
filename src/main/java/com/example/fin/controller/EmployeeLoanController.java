package com.example.fin.controller;

import com.example.fin.service.CustomerBankingService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/employee/loans")
public class EmployeeLoanController {
	private final CustomerBankingService banking;
	public EmployeeLoanController(CustomerBankingService banking) { this.banking = banking; }
	@GetMapping public Object all() { return banking.allLoans(); }
	@PatchMapping("/{id}/decision") public Object decide(@PathVariable String id,
			@RequestBody CustomerBankingService.LoanDecision decision, @AuthenticationPrincipal String actor) {
		return banking.reviewLoan(id, decision, actor);
	}
}
