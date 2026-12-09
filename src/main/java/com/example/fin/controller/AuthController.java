package com.example.fin.controller;

import com.example.fin.dto.AuthResponse;
import com.example.fin.dto.LoginRequest;
import com.example.fin.dto.RegisterRequest;
import com.example.fin.repository.UserRepository;
import com.example.fin.service.AuthService;
import com.example.fin.service.FaceAuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
	private final AuthService authService;
	private final UserRepository users;
	private final FaceAuthService faceAuth;

	public AuthController(AuthService authService, UserRepository users, FaceAuthService faceAuth) {
		this.authService = authService;
		this.users = users;
		this.faceAuth = faceAuth;
	}

	@PostMapping("/register")
	@ResponseStatus(HttpStatus.CREATED)
	public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
		return authService.register(request);
	}

	@PostMapping("/login")
	public AuthResponse login(@Valid @RequestBody LoginRequest request) {
		return authService.login(request);
	}

	public record RefreshRequest(@jakarta.validation.constraints.NotBlank String refreshToken) {}

	@PostMapping("/refresh")
	public AuthResponse refresh(@Valid @RequestBody RefreshRequest request) {
		return authService.refresh(request.refreshToken());
	}

	@PostMapping("/logout")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void logout(@RequestBody(required = false) RefreshRequest request) {
		if (request != null) authService.logout(request.refreshToken());
	}

	public record ChangePasswordRequest(@jakarta.validation.constraints.NotBlank String currentPassword,
		@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(min=8, max=72) String newPassword) {}
	@PostMapping("/change-password")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void changePassword(@AuthenticationPrincipal String email, @Valid @RequestBody ChangePasswordRequest request) {
		authService.changePassword(email, request.currentPassword(), request.newPassword());
	}

	public record FaceChallengeRequest(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Email String email) {}
	public record FaceCompleteRequest(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Email String email,
		@jakarta.validation.constraints.NotBlank String sessionId) {}

	@PostMapping("/face/challenge")
	public FaceAuthService.Challenge createFaceChallenge(@Valid @RequestBody FaceChallengeRequest request) {
		return faceAuth.createChallenge(request.email());
	}

	@PostMapping("/face/complete")
	public AuthResponse completeFaceLogin(@Valid @RequestBody FaceCompleteRequest request) {
		return faceAuth.complete(request.email(), request.sessionId()).orElseThrow(() ->
				new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Face sign-in failed"));
	}

	@GetMapping("/me")
	public AuthResponse.UserResponse me(@AuthenticationPrincipal String email) {
		var user = users.findByEmail(email).orElseThrow(() ->
				new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User no longer exists"));
		return new AuthResponse.UserResponse(user.getId(), user.getName(), user.getEmail(), user.getRole(), user.isFaceAuthEnabled(), user.getCreatedAt());
	}
}
