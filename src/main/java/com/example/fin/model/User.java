package com.example.fin.model;

import java.time.Instant;
import java.time.LocalDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("users")
public class User {
	public enum Role { CUSTOMER, EMPLOYEE, ADMIN }
	@Id private String id;
	@Version private Long version;
	private String name;
	@Indexed(unique = true) private String email;
	private String passwordHash;
	private Instant createdAt = Instant.now();
	private Role role = Role.CUSTOMER;
	private boolean enabled = true;
	private boolean faceAuthEnabled;
	private LocalDate dateOfBirth;
	protected User() {}
	public User(String name, String email, String passwordHash) { this.name=name; this.email=email; this.passwordHash=passwordHash; }
	public String getId() { return id; } public String getName() { return name; }
	public String getEmail() { return email; } public String getPasswordHash() { return passwordHash; }
	public Instant getCreatedAt() { return createdAt; } public Role getRole() { return role; }
	public boolean isEnabled() { return enabled; } public boolean isFaceAuthEnabled() { return faceAuthEnabled; }
	public LocalDate getDateOfBirth() { return dateOfBirth; }
	public void setDateOfBirth(LocalDate dateOfBirth) { this.dateOfBirth = dateOfBirth; }
	public void setRole(Role role) { this.role = role; } public void setEnabled(boolean enabled) { this.enabled = enabled; }
	public void setFaceAuthEnabled(boolean enabled) { this.faceAuthEnabled = enabled; }
	public void setName(String name) { this.name = name; }
	public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
}
