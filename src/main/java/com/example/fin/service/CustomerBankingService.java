package com.example.fin.service;

import com.example.fin.model.BankAccount;
import com.example.fin.model.BankTransaction;
import com.example.fin.model.AuditEvent;
import com.example.fin.model.LoanApplication;
import com.example.fin.model.User;
import com.example.fin.repository.BankAccountRepository;
import com.example.fin.repository.BankTransactionRepository;
import com.example.fin.repository.LoanApplicationRepository;
import com.example.fin.repository.AuditEventRepository;
import com.example.fin.repository.UserRepository;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.security.SecureRandom;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.beans.factory.annotation.Value;

@Service
@Transactional
public class CustomerBankingService {
	private final UserRepository users;
	private final BankAccountRepository accounts;
	private final BankTransactionRepository transactions;
	private final LoanApplicationRepository loans;
	private final AuditEventRepository audit;
	private final BigDecimal defaultLoanRate;
	private static final SecureRandom RANDOM = new SecureRandom();
	public CustomerBankingService(UserRepository users, BankAccountRepository accounts,
			BankTransactionRepository transactions, LoanApplicationRepository loans, AuditEventRepository audit,
			@Value("${app.loans.default-annual-interest-rate:12.0}") BigDecimal defaultLoanRate) {
		this.users = users; this.accounts = accounts; this.transactions = transactions; this.loans = loans; this.audit = audit; this.defaultLoanRate = defaultLoanRate;
	}
	public record AccountView(String id, String accountNumber, BigDecimal balance, BankAccount.Status status, Instant createdAt) {}
	public record TransferRequest(String fromAccount, String toAccount, BigDecimal amount) {}
	public record TransactionView(String id, String accountNumber, BankTransaction.Type type, BigDecimal amount,
		BankTransaction.Status status, String counterparty, String description, Instant createdAt) {}
	public record LoanRequest(BigDecimal principal, int termMonths, String purpose) {}
	public record LoanDecision(LoanApplication.Status status, String reason, BigDecimal annualInterestRate) {}
	public record LoanView(String id, String applicantName, String applicantEmail, BigDecimal principal,
		BigDecimal annualInterestRate, int termMonths, BigDecimal monthlyEmi, String purpose,
		LoanApplication.Status status, String reviewedBy, String reviewReason, Instant appliedAt, Instant reviewedAt) {}

	@Transactional(readOnly = true) public List<AccountView> accountsFor(String email) {
		return accounts.findByOwnerEmailOrderByCreatedAtDesc(email).stream().map(this::view).toList();
	}
	public AccountView openAccount(String email) {
		User owner = customer(email);
		String number;
		do { number = "10" + String.format(Locale.ROOT, "%014d", RANDOM.nextLong(100_000_000_000_000L)); }
		while (accounts.existsByAccountNumber(number));
		return view(accounts.save(new BankAccount(owner, number)));
	}
	public AccountView changeAccountStatus(String email, String id, BankAccount.Status status) {
		if (status == null) throw bad("Account status is required");
		BankAccount ref = accounts.findById(id).orElseThrow(() -> missing("Account not found"));
		if (!ref.getOwnerEmail().equals(email)) throw missing("Account not found");
		BankAccount account = lock(id);
		if (account.getStatus() == BankAccount.Status.CLOSED && status != BankAccount.Status.CLOSED) throw bad("Closed accounts cannot be reopened");
		if (account.getStatus() == BankAccount.Status.FROZEN && status == BankAccount.Status.ACTIVE) throw bad("Only bank staff can reactivate a frozen account");
		if (status == BankAccount.Status.CLOSED && account.getBalance().signum() != 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Transfer out the remaining balance before closing this account");
		if (status == BankAccount.Status.ACTIVE && account.getStatus() == BankAccount.Status.ACTIVE) return view(account);
		account.setStatus(status); return view(accounts.save(account));
	}
	public TransactionView transfer(String email, TransferRequest request) {
		if (request == null || request.fromAccount() == null || request.toAccount() == null || request.fromAccount().equals(request.toAccount())) throw bad("Choose two different accounts");
		BigDecimal amount = amount(request.amount());
		BankAccount sourceRef = accounts.findByAccountNumberAndOwnerEmail(request.fromAccount(), email).orElseThrow(() -> missing("Source account not found"));
		BankAccount targetRef = accounts.findByAccountNumber(request.toAccount()).orElseThrow(() -> missing("Recipient account not found"));
		if (sourceRef.getId().equals(targetRef.getId())) throw bad("Choose two different accounts");
		BankAccount source, target;
		if (sourceRef.getId().compareTo(targetRef.getId()) < 0) { source = lock(sourceRef.getId()); target = lock(targetRef.getId()); }
		else { target = lock(targetRef.getId()); source = lock(sourceRef.getId()); }
		assertActive(source); assertActive(target);
		if (source.getBalance().compareTo(amount) < 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Insufficient funds");
		source.setBalance(source.getBalance().subtract(amount)); target.setBalance(target.getBalance().add(amount));
		accounts.save(source); accounts.save(target);
		transactions.save(new BankTransaction(source, BankTransaction.Type.TRANSFER_OUT, amount, BankTransaction.Status.COMPLETED, target.getAccountNumber(), "Customer transfer"));
		BankTransaction incoming = transactions.save(new BankTransaction(target, BankTransaction.Type.TRANSFER_IN, amount, BankTransaction.Status.COMPLETED, source.getAccountNumber(), "Incoming transfer"));
		audit.save(new AuditEvent(email, "CUSTOMER_TRANSFER", "outAccountId=" + source.getId() + ", inAccountId=" + target.getId() + ", transactionId=" + incoming.getId()));
		return transactionView(incoming);
	}
	public TransactionView recordCashDeposit(String accountNumber, BigDecimal amountValue, String employee) {
		BigDecimal amount = amount(amountValue);
		BankAccount ref = accounts.findByAccountNumber(accountNumber).orElseThrow(() -> missing("Account not found"));
		BankAccount account = lock(ref.getId()); assertActive(account);
		account.setBalance(account.getBalance().add(amount)); accounts.save(account);
		BankTransaction transaction = transactions.save(new BankTransaction(account, BankTransaction.Type.DEPOSIT, amount,
			BankTransaction.Status.COMPLETED, null, "Employee recorded cash deposit"));
		audit.save(new AuditEvent(employee, "CASH_DEPOSIT_RECORDED", "accountId=" + account.getId() + ", transactionId=" + transaction.getId()));
		return transactionView(transaction);
	}
	@Transactional(readOnly = true) public List<TransactionView> history(String email) {
		return accounts.findByOwnerEmailOrderByCreatedAtDesc(email).stream()
			.flatMap(a -> transactions.findByAccountIdOrderByCreatedAtDesc(a.getId()).stream())
			.sorted((a,b) -> b.getCreatedAt().compareTo(a.getCreatedAt())).map(this::transactionView).toList();
	}
	@Transactional(readOnly = true) public byte[] statementCsv(String email) {
		StringBuilder csv = new StringBuilder("transaction_id,account_number,type,amount,status,counterparty,description,created_at\r\n");
		for (TransactionView t : history(email)) {
			csv.append(t.id()).append(',').append(cell(t.accountNumber())).append(',').append(t.type()).append(',')
				.append(t.amount()).append(',').append(t.status()).append(',').append(cell(t.counterparty())).append(',')
				.append(cell(t.description())).append(',').append(t.createdAt()).append("\r\n");
		}
		return csv.toString().getBytes(StandardCharsets.UTF_8);
	}
	public LoanView applyLoan(String email, LoanRequest request) {
		if (request == null || request.principal() == null || request.principal().compareTo(BigDecimal.ZERO) <= 0 || request.principal().scale() > 2 || request.principal().compareTo(new BigDecimal("1000000000")) > 0)
			throw bad("Loan principal must be positive, up to 2 decimal places, and at most 1 billion");
		if (request.termMonths() < 1 || request.termMonths() > 360 || request.purpose() == null || request.purpose().isBlank() || request.purpose().length() > 300)
			throw bad("Loan term must be 1 to 360 months and purpose is required");
		return loanView(loans.save(new LoanApplication(customer(email), request.principal().setScale(2, RoundingMode.UNNECESSARY), defaultLoanRate, request.termMonths(), request.purpose().trim())));
	}
	@Transactional(readOnly = true) public List<LoanView> myLoans(String email) { return loans.findByApplicantEmailOrderByAppliedAtDesc(email).stream().map(this::loanView).toList(); }
	@Transactional(readOnly = true) public List<LoanView> allLoans() { return loans.findAllByOrderByAppliedAtDesc().stream().map(this::loanView).toList(); }
	public LoanView reviewLoan(String id, LoanDecision decision, String employee) {
		if (decision == null || decision.status() == null || decision.status() == LoanApplication.Status.PENDING) throw bad("Decision must be APPROVED or REJECTED");
		if (decision.reason() != null && decision.reason().length() > 500) throw bad("Review reason must be at most 500 characters");
		if (decision.status() == LoanApplication.Status.APPROVED && decision.annualInterestRate() != null
				&& (decision.annualInterestRate().signum() < 0 || decision.annualInterestRate().compareTo(new BigDecimal("100")) > 0)) throw bad("Annual interest rate must be between 0 and 100 percent");
		LoanApplication loan = loans.findById(id).orElseThrow(() -> missing("Loan application not found"));
		if (loan.getStatus() != LoanApplication.Status.PENDING) throw new ResponseStatusException(HttpStatus.CONFLICT, "Loan was already reviewed");
		loan.review(decision.status(), employee, decision.reason() == null ? null : decision.reason().trim(),
			decision.status() == LoanApplication.Status.APPROVED && decision.annualInterestRate() != null ? decision.annualInterestRate() : loan.getAnnualInterestRate());
		loans.save(loan);
		audit.save(new AuditEvent(employee, "LOAN_DECISION_" + decision.status(), "loanId=" + id));
		return loanView(loan);
	}
	private User customer(String email) { return users.findByEmail(email).filter(u -> u.isEnabled() && u.getRole() == User.Role.CUSTOMER).orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Customer access required")); }
	private BankAccount lock(String id) { return accounts.findById(id).orElseThrow(() -> missing("Account not found")); }
	private void assertActive(BankAccount a) { if (a.getStatus() != BankAccount.Status.ACTIVE) throw new ResponseStatusException(HttpStatus.CONFLICT, "Account is not active"); }
	private BigDecimal amount(BigDecimal amount) {
		if (amount == null || amount.signum() <= 0 || amount.scale() > 2 || amount.compareTo(new BigDecimal("1000000000")) > 0) throw bad("Amount must be positive, up to 2 decimal places, and at most 1 billion");
		return amount.setScale(2, RoundingMode.UNNECESSARY);
	}
	private AccountView view(BankAccount a) { return new AccountView(a.getId(), a.getAccountNumber(), a.getBalance(), a.getStatus(), a.getCreatedAt()); }
	private TransactionView transactionView(BankTransaction t) { return new TransactionView(t.getId(), t.getAccountNumber(), t.getType(), t.getAmount(), t.getStatus(), t.getCounterparty(), t.getDescription(), t.getCreatedAt()); }
	private LoanView loanView(LoanApplication l) { return new LoanView(l.getId(), l.getApplicantName(), l.getApplicantEmail(), l.getPrincipal(), l.getAnnualInterestRate(), l.getTermMonths(), emi(l.getPrincipal(), l.getAnnualInterestRate(), l.getTermMonths()), l.getPurpose(), l.getStatus(), l.getReviewedBy(), l.getReviewReason(), l.getAppliedAt(), l.getReviewedAt()); }
	private BigDecimal emi(BigDecimal principal, BigDecimal annualPercent, int months) {
		MathContext mc = new MathContext(16, RoundingMode.HALF_UP);
		BigDecimal monthlyRate = annualPercent.divide(new BigDecimal("1200"), mc);
		if (monthlyRate.signum() == 0) return principal.divide(BigDecimal.valueOf(months), 2, RoundingMode.HALF_UP);
		BigDecimal factor = BigDecimal.ONE.add(monthlyRate, mc).pow(months, mc);
		return principal.multiply(monthlyRate, mc).multiply(factor, mc).divide(factor.subtract(BigDecimal.ONE, mc), 2, RoundingMode.HALF_UP);
	}
	private String cell(String value) {
		if (value == null) return "";
		String safe = value.replace("\"", "\"\"");
		if (safe.matches("^[=+@\\-].*")) safe = "'" + safe;
		return "\"" + safe + "\"";
	}
	private ResponseStatusException bad(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
	private ResponseStatusException missing(String message) { return new ResponseStatusException(HttpStatus.NOT_FOUND, message); }
}
