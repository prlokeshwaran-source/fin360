package com.example.fin.service;

import com.example.fin.model.*;
import com.example.fin.repository.*;
import com.example.fin.model.KycDocument;
import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.example.fin.dto.RegisterRequest;
import com.fasterxml.jackson.databind.ObjectMapper;

@Service
@Transactional
public class AdminService {
	private final UserRepository users;
	private final BankAccountRepository accounts;
	private final BankTransactionRepository transactions;
	private final AuditEventRepository audit;
	private final PasswordEncoder passwordEncoder;
	private final GeminiAnalysisService gemini;
	private final ObjectMapper mapper;
	private final KycDocumentRepository kycDocuments;
	public AdminService(UserRepository users, BankAccountRepository accounts, BankTransactionRepository transactions, AuditEventRepository audit, PasswordEncoder passwordEncoder, GeminiAnalysisService gemini, ObjectMapper mapper, KycDocumentRepository kycDocuments) {
		this.users = users; this.accounts = accounts; this.transactions = transactions; this.audit = audit; this.passwordEncoder = passwordEncoder; this.gemini = gemini; this.mapper = mapper; this.kycDocuments = kycDocuments;
	}
	public record UserView(String id, String name, String email, User.Role role, boolean enabled, boolean faceAuthEnabled, Instant createdAt) {}
	public record AccountView(String id, String ownerId, String ownerEmail, String accountNumber, BigDecimal balance, BankAccount.Status status, Instant createdAt) {}
	public record TransactionView(String id, String accountId, String accountNumber, String ownerId, String ownerEmail, BankTransaction.Type type, BigDecimal amount, BankTransaction.Status status, boolean suspicious, String fraudReason, Instant createdAt) {}
	public record Report(long users, long employees, long customers, long enabledUsers, long accounts, long activeAccounts, long transactions, long suspiciousTransactions, BigDecimal totalBalance) {}

	@Transactional(readOnly = true) public java.util.List<UserView> users() {
		return users.findAll().stream().map(u -> new UserView(u.getId(), u.getName(), u.getEmail(), u.getRole(), u.isEnabled(), u.isFaceAuthEnabled(), u.getCreatedAt())).toList();
	}
	public UserView createUser(RegisterRequest request, User.Role role, String actor) {
		String email = request.email().trim().toLowerCase(java.util.Locale.ROOT);
		if (users.existsByEmail(email)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
		if (role == User.Role.ADMIN) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Create CUSTOMER or EMPLOYEE accounts here; promote admins through a secured operator process");
		User u = new User(request.name().trim(), email, passwordEncoder.encode(request.password()));
		u.setRole(role); users.save(u); record(actor, "USER_CREATED", "userId=" + u.getId() + ", role=" + role);
		return new UserView(u.getId(), u.getName(), u.getEmail(), u.getRole(), u.isEnabled(), u.isFaceAuthEnabled(), u.getCreatedAt());
	}
	public UserView updateUser(String id, User.Role role, Boolean enabled, Boolean faceAuthEnabled, String actor) {
		User u = users.findById(id).orElseThrow(() -> notFound("User not found"));
		if (role != null) u.setRole(role);
		if (enabled != null) u.setEnabled(enabled);
		if (faceAuthEnabled != null) {
			if (u.getRole() != User.Role.CUSTOMER && faceAuthEnabled) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Face sign-in can only be enabled for customers");
			if (faceAuthEnabled && !kycDocuments.existsByUserIdAndStatus(u.getId(), KycDocument.Status.VERIFIED)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Customer needs an employee-verified KYC document before face sign-in can be enabled");
			u.setFaceAuthEnabled(faceAuthEnabled);
		}
		if (u.getRole() != User.Role.CUSTOMER) u.setFaceAuthEnabled(false);
		users.save(u); record(actor, "USER_UPDATED", "userId=" + id + ", role=" + u.getRole() + ", enabled=" + u.isEnabled() + ", faceAuth=" + u.isFaceAuthEnabled());
		return new UserView(u.getId(), u.getName(), u.getEmail(), u.getRole(), u.isEnabled(), u.isFaceAuthEnabled(), u.getCreatedAt());
	}
	@Transactional(readOnly = true) public java.util.List<AccountView> accounts() {
		return accounts.findAll().stream().map(this::accountView).toList();
	}
	public AccountView updateAccount(String id, BankAccount.Status status, String actor) {
		BankAccount a = accounts.findById(id).orElseThrow(() -> notFound("Account not found"));
		a.setStatus(status); accounts.save(a); record(actor, "ACCOUNT_STATUS_UPDATED", "accountId=" + id + ", status=" + status);
		return accountView(a);
	}
	@Transactional(readOnly = true) public java.util.List<TransactionView> transactions() {
		return transactions.findAll().stream().map(this::transactionView).toList();
	}
	@Transactional(readOnly = true) public java.util.List<TransactionView> fraudAlerts() {
		return transactions.findBySuspiciousTrueOrderByCreatedAtDesc().stream().map(this::transactionView).toList();
	}
	@Transactional(readOnly = true) public GeminiAnalysisService.Analysis analyzeFraudAlerts() {
		var signals = transactions.findBySuspiciousTrueOrderByCreatedAtDesc().stream().limit(50)
			.map(t -> java.util.Map.of("transactionId", t.getId(), "accountId", t.getAccountId(),
				"type", t.getType(), "amount", t.getAmount(), "status", t.getStatus(),
				"flaggedReason", t.getFraudReason() == null ? "unspecified" : t.getFraudReason(), "time", t.getCreatedAt())).toList();
		return gemini.analyze("Analyze these pre-flagged banking transactions for fraud-monitoring triage. Summarize patterns, explain which signals deserve human review, and state limitations. Do not declare fraud as fact or recommend automatic account actions. Do not infer identity. Return concise plain text.", toJson(signals));
	}
	@Transactional(readOnly = true) public java.util.List<AuditEvent> auditEvents() { return audit.findAll(org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC, "createdAt")); }
	@Transactional(readOnly = true) public java.util.List<AuditEvent> faceAuthEvents() {
		return audit.findAll(org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC, "createdAt"))
			.stream().filter(e -> e.getAction() != null && e.getAction().startsWith("FACE_AUTH_")).toList();
	}
	@Transactional(readOnly = true) public Report report() {
		var allUsers = users.findAll(); var allAccounts = accounts.findAll();
		return new Report(allUsers.size(), allUsers.stream().filter(u -> u.getRole() == User.Role.EMPLOYEE).count(),
			allUsers.stream().filter(u -> u.getRole() == User.Role.CUSTOMER).count(), allUsers.stream().filter(User::isEnabled).count(),
			allAccounts.size(), allAccounts.stream().filter(a -> a.getStatus() == BankAccount.Status.ACTIVE).count(),
			transactions.count(), transactions.countBySuspiciousTrue(), allAccounts.stream().map(BankAccount::getBalance).reduce(BigDecimal.ZERO, BigDecimal::add));
	}
	@Transactional(readOnly = true) public GeminiAnalysisService.Analysis summarizeAuditActivity() {
		var events = audit.findAll(org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC, "createdAt"))
			.stream().limit(30).map(e -> java.util.Map.of("action", e.getAction(),
				"details", e.getDetails() == null ? "" : e.getDetails(), "time", e.getCreatedAt())).toList();
		var input = java.util.Map.of("report", report(), "recentAdminEvents", events);
		return gemini.analyze("Summarize this financial system report and recent admin activity for an administrator. Highlight notable counts and activity patterns, identify any limits in the data, and do not make unsupported compliance or fraud claims. Actor emails and customer details are intentionally omitted. Return concise plain text.", toJson(input));
	}
	private String toJson(Object value) {
		try { return mapper.writeValueAsString(value); }
		catch (Exception ex) { throw new IllegalStateException("Could not prepare analysis data", ex); }
	}
	public void recordAuditView(String actor) { record(actor, "AUDIT_LOG_VIEWED", ""); }
	private void record(String actor, String action, String details) { audit.save(new AuditEvent(actor, action, details)); }
	private AccountView accountView(BankAccount a) { return new AccountView(a.getId(), a.getOwnerId(), a.getOwnerEmail(), a.getAccountNumber(), a.getBalance(), a.getStatus(), a.getCreatedAt()); }
	private TransactionView transactionView(BankTransaction t) { return new TransactionView(t.getId(), t.getAccountId(), t.getAccountNumber(), t.getOwnerId(), t.getOwnerEmail(), t.getType(), t.getAmount(), t.getStatus(), t.isSuspicious(), t.getFraudReason(), t.getCreatedAt()); }
	private ResponseStatusException notFound(String message) { return new ResponseStatusException(HttpStatus.NOT_FOUND, message); }
}
