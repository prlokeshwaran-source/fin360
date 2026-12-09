package com.example.fin.model;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("disputes")
public class Dispute {
	public enum Status { OPEN, UNDER_REVIEW, RESOLVED, REJECTED }
	@Id private String id;
	@Version private Long version;
	@Indexed private String customerEmail;
	private String customerId;
	private String transactionId;
	private String category;
	private String description;
	private Status status = Status.OPEN;
	private String resolution;
	private String handledBy;
	private Instant createdAt = Instant.now();
	private Instant updatedAt = createdAt;
	protected Dispute() {}
	public Dispute(User customer, String transactionId, String category, String description) {
		this.customerId = customer.getId(); this.customerEmail = customer.getEmail(); this.transactionId = transactionId;
		this.category = category; this.description = description;
	}
	public void decide(Status status, String resolution, String employee) {
		this.status = status; this.resolution = resolution; this.handledBy = employee; this.updatedAt = Instant.now();
	}
	public String getId() { return id; }
	public String getCustomerEmail() { return customerEmail; }
	public String getTransactionId() { return transactionId; }
	public String getCategory() { return category; }
	public String getDescription() { return description; }
	public Status getStatus() { return status; }
	public String getResolution() { return resolution; }
	public String getHandledBy() { return handledBy; }
	public Instant getCreatedAt() { return createdAt; }
	public Instant getUpdatedAt() { return updatedAt; }
}
