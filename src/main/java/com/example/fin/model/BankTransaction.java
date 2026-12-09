package com.example.fin.model;

import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("bank_transactions")
public class BankTransaction {
	public enum Type { DEPOSIT, WITHDRAWAL, TRANSFER, TRANSFER_IN, TRANSFER_OUT, PAYMENT }
	public enum Status { PENDING, COMPLETED, FAILED, REVERSED }
	@Id private String id;
	@Indexed private String accountId;
	private String accountNumber;
	private String ownerId;
	private String ownerEmail;
	private String ownerName;
	private Type type;
	private BigDecimal amount;
	private Status status;
	private boolean suspicious;
	private String fraudReason;
	private String counterparty;
	private String description;
	private String investigationStatus;
	private String investigatedBy;
	private String investigationNotes;
	private Instant investigatedAt;
	private Instant createdAt = Instant.now();
	protected BankTransaction() {}
	public BankTransaction(BankAccount account, Type type, BigDecimal amount, Status status, boolean suspicious, String fraudReason) {
		this.accountId=account.getId(); this.accountNumber=account.getAccountNumber(); this.ownerId=account.getOwnerId();
		this.ownerEmail=account.getOwnerEmail(); this.ownerName=account.getOwnerName(); this.type=type; this.amount=amount; this.status=status; this.suspicious=suspicious; this.fraudReason=fraudReason;
	}
	public BankTransaction(BankAccount account, Type type, BigDecimal amount, Status status, String counterparty, String description) {
		this(account,type,amount,status,false,null); this.counterparty=counterparty; this.description=description;
	}
	public String getId() { return id; } public String getAccountId() { return accountId; }
	public String getAccountNumber() { return accountNumber; } public String getOwnerId() { return ownerId; }
	public String getOwnerEmail() { return ownerEmail; } public String getOwnerName() { return ownerName; }
	public Type getType() { return type; } public BigDecimal getAmount() { return amount; }
	public Status getStatus() { return status; } public boolean isSuspicious() { return suspicious; }
	public String getFraudReason() { return fraudReason; } public Instant getCreatedAt() { return createdAt; }
	public String getCounterparty() { return counterparty; } public String getDescription() { return description; }
	public String getInvestigationStatus() { return investigationStatus; }
	public String getInvestigatedBy() { return investigatedBy; }
	public String getInvestigationNotes() { return investigationNotes; }
	public Instant getInvestigatedAt() { return investigatedAt; }
	public void investigate(String status, String notes, String employee) {
		this.investigationStatus = status; this.investigationNotes = notes; this.investigatedBy = employee; this.investigatedAt = Instant.now();
	}
}
