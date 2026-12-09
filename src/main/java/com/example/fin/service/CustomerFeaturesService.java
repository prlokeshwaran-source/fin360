package com.example.fin.service;

import com.example.fin.dto.AuthResponse;
import com.example.fin.model.*;
import com.example.fin.repository.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class CustomerFeaturesService {
	private final UserRepository users;
	private final BeneficiaryRepository beneficiaries;
	private final BankTransactionRepository transactions;
	private final DisputeRepository disputes;
	private final NotificationRepository notifications;
	private final AuditEventRepository audit;
	private final KycService kyc;
	public CustomerFeaturesService(UserRepository users, BeneficiaryRepository beneficiaries, BankTransactionRepository transactions,
			DisputeRepository disputes, NotificationRepository notifications, AuditEventRepository audit, KycService kyc) {
		this.users = users; this.beneficiaries = beneficiaries; this.transactions = transactions;
		this.disputes = disputes; this.notifications = notifications; this.audit = audit; this.kyc = kyc;
	}
	public record Profile(String id, String name, String email, LocalDate dateOfBirth, User.Role role, boolean faceAuthEnabled, Instant createdAt) {}
	public record BeneficiaryRequest(String name, String accountNumber, String bankName) {}
	public record DisputeRequest(String transactionId, String category, String description) {}
	public record DisputeDecision(Dispute.Status status, String resolution) {}
	public record TransactionInvestigation(String status, String notes) {}

	@Transactional(readOnly = true)
	public Profile profile(String email) { return profile(user(email)); }
	public Profile updateProfile(String email, KycService.ProfileRequest request) {
		kyc.updateProfile(email, request);
		return profile(user(email));
	}
	@Transactional(readOnly = true)
	public List<Beneficiary> beneficiaries(String email) { user(email); return beneficiaries.findByCustomerEmailOrderByCreatedAtDesc(email); }
	public Beneficiary addBeneficiary(String email, BeneficiaryRequest request) {
		User customer = user(email);
		if (request == null || blank(request.name()) || request.name().trim().length() > 100
				|| request.accountNumber() == null || !request.accountNumber().matches("[A-Za-z0-9]{6,34}")
				|| (request.bankName() != null && request.bankName().trim().length() > 100))
			throw bad("Name, a 6 to 34 character account number, and a bank name up to 100 characters are required");
		String number = request.accountNumber().trim();
		if (beneficiaries.existsByCustomerEmailAndAccountNumber(email, number)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Beneficiary already exists");
		Beneficiary saved = beneficiaries.save(new Beneficiary(customer, request.name().trim(), number,
			request.bankName() == null ? "" : request.bankName().trim()));
		audit.save(new AuditEvent(email, "BENEFICIARY_CREATED", "beneficiaryId=" + saved.getId()));
		return saved;
	}
	public void deleteBeneficiary(String email, String id) {
		Beneficiary item = beneficiaries.findByIdAndCustomerEmail(id, email).orElseThrow(() -> missing("Beneficiary not found"));
		beneficiaries.delete(item); audit.save(new AuditEvent(email, "BENEFICIARY_DELETED", "beneficiaryId=" + id));
	}
	public Dispute createDispute(String email, DisputeRequest request) {
		User customer = user(email);
		if (request == null || blank(request.transactionId()) || blank(request.category()) || request.category().trim().length() > 60
				|| blank(request.description()) || request.description().trim().length() > 2000)
			throw bad("transactionId, category (up to 60 characters), and description (up to 2000 characters) are required");
		BankTransaction transaction = transactions.findById(request.transactionId()).orElseThrow(() -> missing("Transaction not found"));
		if (!transaction.getOwnerEmail().equalsIgnoreCase(email)) throw missing("Transaction not found");
		Dispute dispute = disputes.save(new Dispute(customer, transaction.getId(), request.category().trim(), request.description().trim()));
		notifications.save(new Notification(email, "DISPUTE", "Your dispute has been received", dispute.getId()));
		audit.save(new AuditEvent(email, "DISPUTE_CREATED", "disputeId=" + dispute.getId()));
		return dispute;
	}
	@Transactional(readOnly = true)
	public List<Dispute> myDisputes(String email) { user(email); return disputes.findByCustomerEmailOrderByCreatedAtDesc(email); }
	@Transactional(readOnly = true)
	public List<Dispute> allDisputes() { return disputes.findAllByOrderByCreatedAtDesc(); }
	public Dispute decideDispute(String id, DisputeDecision decision, String employee) {
		if (decision == null || decision.status() == null || decision.status() == Dispute.Status.OPEN
				|| (decision.status() != Dispute.Status.UNDER_REVIEW && blank(decision.resolution()))
				|| (decision.resolution() != null && decision.resolution().trim().length() > 1000))
			throw bad("Choose UNDER_REVIEW, RESOLVED, or REJECTED; a resolution is required to close a dispute");
		Dispute dispute = disputes.findById(id).orElseThrow(() -> missing("Dispute not found"));
		dispute.decide(decision.status(), decision.resolution() == null ? null : decision.resolution().trim(), employee);
		disputes.save(dispute);
		notifications.save(new Notification(dispute.getCustomerEmail(), "DISPUTE_UPDATE", "Your dispute status is " + dispute.getStatus(), dispute.getId()));
		audit.save(new AuditEvent(employee, "DISPUTE_" + dispute.getStatus(), "disputeId=" + id));
		return dispute;
	}
	@Transactional(readOnly = true)
	public List<Notification> notifications(String email) { user(email); return notifications.findByCustomerEmailOrderByCreatedAtDesc(email); }
	public Notification markNotificationRead(String email, String id) {
		Notification item = notifications.findByIdAndCustomerEmail(id, email).orElseThrow(() -> missing("Notification not found"));
		item.markRead(); return notifications.save(item);
	}
	@Transactional(readOnly = true)
	public List<BankTransaction> investigations() { return transactions.findBySuspiciousTrueOrStatusOrderByCreatedAtDesc(true, BankTransaction.Status.FAILED); }
	public BankTransaction investigate(String id, TransactionInvestigation request, String employee) {
		if (request == null || request.status() == null || !List.of("OPEN", "CLEARED", "ESCALATED").contains(request.status().trim().toUpperCase(java.util.Locale.ROOT))
				|| request.notes() == null || request.notes().isBlank() || request.notes().trim().length() > 2000)
			throw bad("status must be OPEN, CLEARED, or ESCALATED and notes are required (up to 2000 characters)");
		BankTransaction item = transactions.findById(id).orElseThrow(() -> missing("Transaction not found"));
		item.investigate(request.status().trim().toUpperCase(java.util.Locale.ROOT), request.notes().trim(), employee);
		transactions.save(item); audit.save(new AuditEvent(employee, "TRANSACTION_INVESTIGATED", "transactionId=" + id + ", status=" + item.getInvestigationStatus()));
		return item;
	}
	private User user(String email) { return users.findByEmail(email).filter(u -> u.isEnabled() && u.getRole() == User.Role.CUSTOMER).orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Customer access required")); }
	private Profile profile(User u) { return new Profile(u.getId(), u.getName(), u.getEmail(), u.getDateOfBirth(), u.getRole(), u.isFaceAuthEnabled(), u.getCreatedAt()); }
	private boolean blank(String value) { return value == null || value.isBlank(); }
	private ResponseStatusException bad(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
	private ResponseStatusException missing(String message) { return new ResponseStatusException(HttpStatus.NOT_FOUND, message); }
}
