package com.example.fin.model;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("audit_events")
public class AuditEvent {
	@Id private String id;
	private String actorEmail;
	private String action;
	private String details;
	private Instant createdAt = Instant.now();
	protected AuditEvent() {}
	public AuditEvent(String actorEmail, String action, String details) { this.actorEmail=actorEmail; this.action=action; this.details=details; }
	public String getId() { return id; } public String getActorEmail() { return actorEmail; }
	public String getAction() { return action; } public String getDetails() { return details; }
	public Instant getCreatedAt() { return createdAt; }
}
