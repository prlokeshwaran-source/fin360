package com.example.fin.controller;

import com.example.fin.service.CustomerBankingService;
import java.math.BigDecimal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/employee/accounts")
public class EmployeeTransactionController {
	private final CustomerBankingService banking;
	public EmployeeTransactionController(CustomerBankingService banking) { this.banking = banking; }
	public record DepositRequest(BigDecimal amount) {}
	@PostMapping("/{accountNumber}/deposits") public Object deposit(@PathVariable String accountNumber,
			@RequestBody DepositRequest request, @AuthenticationPrincipal String employee) {
		return banking.recordCashDeposit(accountNumber, request == null ? null : request.amount(), employee);
	}
}
