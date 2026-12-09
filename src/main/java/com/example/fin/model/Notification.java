package com.example.fin.model;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("notifications")
public class Notification {
	@Id private String id;
	@Indexed private String customerEmail;
	private String type;
	private String message;
	private String relatedId;
	private boolean read;
	private Instant createdAt = Instant.now();
	protected Notification() {}
	public Notification(String customerEmail, String type, String message, String relatedId) {
		this.customerEmail = customerEmail; this.type = type; this.message = message; this.relatedId = relatedId;
	}
	public void markRead() { read = true; }
	public String getId() { return id; }
	public String getCustomerEmail() { return customerEmail; }
	public String getType() { return type; }
	public String getMessage() { return message; }
	public String getRelatedId() { return relatedId; }
	public boolean isRead() { return read; }
	public Instant getCreatedAt() { return createdAt; }
}
