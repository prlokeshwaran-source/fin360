package com.example.fin.model;

import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("bank_accounts")
public class BankAccount {
	public enum Status { ACTIVE, FROZEN, CLOSED }
	@Id private String id;
	@Version private Long version;
	private String ownerId;
	@Indexed private String ownerEmail;
	private String ownerName;
	@Indexed(unique = true) private String accountNumber;
	private BigDecimal balance = BigDecimal.ZERO;
	private Status status = Status.ACTIVE;
	private Instant createdAt = Instant.now();
	protected BankAccount() {}
	public BankAccount(User owner, String accountNumber) { this.ownerId=owner.getId(); this.ownerEmail=owner.getEmail(); this.ownerName=owner.getName(); this.accountNumber=accountNumber; }
	public String getId() { return id; } public String getOwnerId() { return ownerId; }
	public String getOwnerEmail() { return ownerEmail; } public String getOwnerName() { return ownerName; }
	public String getAccountNumber() { return accountNumber; } public BigDecimal getBalance() { return balance; }
	public Status getStatus() { return status; } public Instant getCreatedAt() { return createdAt; }
	public void setStatus(Status status) { this.status=status; } public void setBalance(BigDecimal balance) { this.balance=balance; }
}
