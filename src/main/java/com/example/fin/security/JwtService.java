package com.example.fin.security;

import com.example.fin.model.User;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
	private final SecretKey key;
	private final Duration lifetime;

	public JwtService(@Value("${app.jwt.secret}") String secret,
			@Value("${app.jwt.lifetime:PT1H}") Duration lifetime) {
		this.key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret));
		this.lifetime = lifetime;
	}

	public String createToken(User user, String authMethod) {
		Instant now = Instant.now();
		return Jwts.builder().subject(user.getEmail()).claim("role", user.getRole().name()).claim("amr", authMethod).issuedAt(Date.from(now))
				.expiration(Date.from(now.plus(lifetime))).signWith(key).compact();
	}

	public String getSubject(String token) {
		return Jwts.parser().verifyWith(key).build().parseSignedClaims(token)
				.getPayload().getSubject();
	}

	public String getRole(String token) {
		String role = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload().get("role", String.class);
		return role == null ? "CUSTOMER" : role;
	}

	public String getAuthenticationMethod(String token) {
		String method = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload().get("amr", String.class);
		return method == null ? "PASSWORD" : method;
	}

	public Instant getExpiresAt() { return Instant.now().plus(lifetime); }
}
