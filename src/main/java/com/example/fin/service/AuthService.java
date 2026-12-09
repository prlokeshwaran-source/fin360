package com.example.fin.service;

import com.example.fin.dto.AuthResponse;
import com.example.fin.dto.LoginRequest;
import com.example.fin.dto.RegisterRequest;
import com.example.fin.model.User;
import com.example.fin.repository.UserRepository;
import com.example.fin.repository.RefreshTokenRepository;
import com.example.fin.model.RefreshToken;
import com.example.fin.security.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {
	private final UserRepository users;
	private final PasswordEncoder passwordEncoder;
	private final JwtService jwtService;
	private final RefreshTokenRepository refreshTokens;
	private final java.time.Duration refreshLifetime;

	public AuthService(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService, RefreshTokenRepository refreshTokens,
			@Value("${app.jwt.refresh-lifetime:P30D}") java.time.Duration refreshLifetime) {
		this.users = users;
		this.passwordEncoder = passwordEncoder;
		this.jwtService = jwtService;
		this.refreshTokens = refreshTokens;
		this.refreshLifetime = refreshLifetime;
	}

	@Transactional
	public AuthResponse register(RegisterRequest request) {
		String email = normalizeEmail(request.email());
		if (users.existsByEmail(email)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
		}
		User user = users.save(new User(request.name().trim(), email,
				passwordEncoder.encode(request.password())));
		return response(user, "PASSWORD");
	}

	@Transactional
	public AuthResponse login(LoginRequest request) {
		String email = normalizeEmail(request.email());
		User user = users.findByEmail(email)
				.filter(found -> found.isEnabled() && passwordEncoder.matches(request.password(), found.getPasswordHash()))
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED,
						"Invalid email or password"));
		if (user.getRole() == User.Role.CUSTOMER && user.isFaceAuthEnabled())
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Face sign-in is required for this account");
		return response(user, "PASSWORD");
	}

	@Transactional
	public AuthResponse refresh(String rawToken) {
		String hash = hash(rawToken);
		RefreshToken old = refreshTokens.findByTokenHash(hash)
			.filter(token -> token.getRevokedAt() == null && token.getExpiresAt().isAfter(java.time.Instant.now()))
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid or expired refresh token"));
		User refreshUser=users.findByEmail(old.getUserEmail()).filter(User::isEnabled)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid or expired refresh token"));
		String method = old.getAuthMethod() == null ? "PASSWORD" : old.getAuthMethod();
		if (refreshUser.getRole() == User.Role.CUSTOMER && refreshUser.isFaceAuthEnabled() && !"FACE".equals(method))
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Face sign-in is required for this account");
		old.revoke();
		refreshTokens.save(old);
		return response(refreshUser, method);
	}

	@Transactional
	public AuthResponse faceLogin(String email) {
		User user = users.findByEmail(normalizeEmail(email))
			.filter(found -> found.isEnabled() && found.getRole() == User.Role.CUSTOMER && found.isFaceAuthEnabled())
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Face sign-in failed"));
		return response(user, "FACE");
	}

	@Transactional
	public void logout(String rawToken) {
		if (rawToken == null || rawToken.isBlank()) return;
		refreshTokens.findByTokenHash(hash(rawToken)).ifPresent(token -> { token.revoke(); refreshTokens.save(token); });
	}

	@Transactional
	public void changePassword(String email, String currentPassword, String newPassword) {
		User user = users.findByEmail(normalizeEmail(email)).filter(User::isEnabled)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User no longer exists or is disabled"));
		if (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPasswordHash()))
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Current password is incorrect");
		if (newPassword == null || newPassword.length() < 8 || newPassword.length() > 72 || passwordEncoder.matches(newPassword, user.getPasswordHash()))
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "New password must be 8 to 72 characters and differ from the current password");
		user.setPasswordHash(passwordEncoder.encode(newPassword));
		users.save(user);
		var activeTokens = refreshTokens.findByUserEmailAndRevokedAtIsNull(user.getEmail());
		activeTokens.forEach(RefreshToken::revoke);
		refreshTokens.saveAll(activeTokens);
	}

	private AuthResponse response(User user, String authMethod) {
		String raw = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes(32));
		java.time.Instant expires = java.time.Instant.now().plus(refreshLifetime);
		refreshTokens.save(new RefreshToken(user, hash(raw), expires, authMethod));
		return AuthResponse.from(jwtService.createToken(user, authMethod), jwtService.getExpiresAt(), raw, expires, user);
	}
	private byte[] randomBytes(int count) { byte[] bytes = new byte[count]; new java.security.SecureRandom().nextBytes(bytes); return bytes; }
	private String hash(String token) {
		try { return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(token.getBytes(java.nio.charset.StandardCharsets.UTF_8))); }
		catch (java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
	}

	private String normalizeEmail(String email) { return email.trim().toLowerCase(java.util.Locale.ROOT); }
}
