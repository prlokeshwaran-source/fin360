package com.example.fin.model;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("beneficiaries")
public class Beneficiary {
	@Id private String id;
	@Indexed private String customerEmail;
	private String customerId;
	private String name;
	private String accountNumber;
	private String bankName;
	private Instant createdAt = Instant.now();
	protected Beneficiary() {}
	public Beneficiary(User customer, String name, String accountNumber, String bankName) {
		this.customerId = customer.getId(); this.customerEmail = customer.getEmail(); this.name = name;
		this.accountNumber = accountNumber; this.bankName = bankName;
	}
	public String getId() { return id; }
	public String getCustomerEmail() { return customerEmail; }
	public String getName() { return name; }
	public String getAccountNumber() { return accountNumber; }
	public String getBankName() { return bankName; }
	public Instant getCreatedAt() { return createdAt; }
}
