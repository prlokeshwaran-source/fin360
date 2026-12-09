package com.example.fin.model;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("face_auth_challenges")
public class FaceAuthChallenge {
	@Id private String id;
	@Version private Long version;
	private String userId;
	@Indexed private String userEmail;
	@Indexed(unique = true) private String sessionId;
	private Instant expiresAt;
	private boolean used;
	private Instant createdAt=Instant.now();
	protected FaceAuthChallenge() {}
	public FaceAuthChallenge(User user, String sessionId, Instant expiresAt) { this.userId=user.getId(); this.userEmail=user.getEmail(); this.sessionId=sessionId; this.expiresAt=expiresAt; }
	public String getId() { return id; } public String getUserId() { return userId; }
	public String getUserEmail() { return userEmail; } public String getSessionId() { return sessionId; }
	public Instant getExpiresAt() { return expiresAt; } public boolean isUsed() { return used; }
	public Instant getCreatedAt() { return createdAt; } public void consume() { used=true; }
}
