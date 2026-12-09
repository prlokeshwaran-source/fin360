package com.example.fin.model;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("refresh_tokens")
public class RefreshToken {
	@Id private String id;
	@Version private Long version;
	@Indexed private String userId;
	private String userEmail;
	@Indexed(unique = true) private String tokenHash;
	private Instant expiresAt;
	private String authMethod;
	private Instant revokedAt;
	private Instant createdAt=Instant.now();
	protected RefreshToken() {}
	public RefreshToken(User user, String tokenHash, Instant expiresAt, String authMethod) {
		this.userId=user.getId(); this.userEmail=user.getEmail(); this.tokenHash=tokenHash; this.expiresAt=expiresAt; this.authMethod=authMethod;
	}
	public String getId() { return id; } public String getUserId() { return userId; }
	public String getUserEmail() { return userEmail; } public String getTokenHash() { return tokenHash; }
	public Instant getExpiresAt() { return expiresAt; } public String getAuthMethod() { return authMethod; }
	public Instant getRevokedAt() { return revokedAt; } public void revoke() { this.revokedAt=Instant.now(); }
}
