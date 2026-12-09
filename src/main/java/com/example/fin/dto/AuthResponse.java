package com.example.fin.dto;

import com.example.fin.model.User;
import java.time.Instant;

public record AuthResponse(String accessToken, String tokenType, Instant expiresAt, String refreshToken,
		Instant refreshExpiresAt, UserResponse user) {
	public static AuthResponse from(String token, Instant expiresAt, String refreshToken, Instant refreshExpiresAt, User user) {
		return new AuthResponse(token, "Bearer", expiresAt, refreshToken, refreshExpiresAt,
				new UserResponse(user.getId(), user.getName(), user.getEmail(), user.getRole(), user.isFaceAuthEnabled(), user.getCreatedAt()));
	}

	public record UserResponse(String id, String name, String email, User.Role role, boolean faceAuthEnabled, Instant createdAt) {}
}
