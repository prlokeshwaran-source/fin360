package com.example.fin.service;

import com.example.fin.dto.AuthResponse;
import com.example.fin.model.AuditEvent;
import com.example.fin.model.FaceAuthChallenge;
import com.example.fin.model.User;
import com.example.fin.repository.AuditEventRepository;
import com.example.fin.repository.FaceAuthChallengeRepository;
import com.example.fin.repository.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.services.rekognition.RekognitionClient;
import software.amazon.awssdk.services.rekognition.model.CompareFacesRequest;
import software.amazon.awssdk.services.rekognition.model.CreateFaceLivenessSessionRequest;
import software.amazon.awssdk.services.rekognition.model.GetFaceLivenessSessionResultsRequest;
import software.amazon.awssdk.services.rekognition.model.GetFaceLivenessSessionResultsResponse;
import software.amazon.awssdk.services.rekognition.model.Image;
import software.amazon.awssdk.services.rekognition.model.QualityFilter;

@Service
public class FaceAuthService {
	public record Challenge(String sessionId, Instant expiresAt) {}
	private final UserRepository users;
	private final FaceAuthChallengeRepository challenges;
	private final AuditEventRepository audit;
	private final KycService kyc;
	private final AuthService auth;
	private final RekognitionClient rekognition;
	private final float livenessThreshold;
	private final float similarityThreshold;
	public FaceAuthService(UserRepository users, FaceAuthChallengeRepository challenges, AuditEventRepository audit,
			KycService kyc, AuthService auth, RekognitionClient rekognition,
			@Value("${app.face.liveness-threshold:90}") float livenessThreshold,
			@Value("${app.face.similarity-threshold:95}") float similarityThreshold) {
		this.users = users; this.challenges = challenges; this.audit = audit; this.kyc = kyc; this.auth = auth;
		this.rekognition = rekognition; this.livenessThreshold = livenessThreshold; this.similarityThreshold = similarityThreshold;
	}
	@Transactional
	public Challenge createChallenge(String email) {
		User user = eligibleUser(email);
		if (challenges.countByUserEmailAndCreatedAtAfter(user.getEmail(), Instant.now().minus(Duration.ofMinutes(15))) >= 5)
			throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many face sign-in attempts; try again later");
		kyc.verifiedFaceReference(user.getEmail());
		String sessionId;
		try {
			sessionId = rekognition.createFaceLivenessSession(CreateFaceLivenessSessionRequest.builder().build()).sessionId();
		} catch (RuntimeException ex) { throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Biometric provider could not start a liveness check"); }
		Instant expiresAt = Instant.now().plus(Duration.ofMinutes(5));
		challenges.save(new FaceAuthChallenge(user, sessionId, expiresAt));
		audit.save(new AuditEvent(user.getEmail(), "FACE_AUTH_CHALLENGE_CREATED", ""));
		return new Challenge(sessionId, expiresAt);
	}
	@Transactional
	public Optional<AuthResponse> complete(String email, String sessionId) {
		if (sessionId == null || !sessionId.matches("[0-9a-fA-F-]{36}")) return Optional.empty();
		FaceAuthChallenge challenge = challenges.findBySessionIdAndUserEmailIgnoreCase(sessionId, email)
			.filter(c -> !c.isUsed() && c.getExpiresAt().isAfter(Instant.now()))
			.orElse(null);
		if (challenge == null) return Optional.empty();
		User challengeUser=users.findByEmail(challenge.getUserEmail()).filter(u -> u.isEnabled() && u.isFaceAuthEnabled() && u.getRole()==User.Role.CUSTOMER).orElse(null);
		if(challengeUser==null || !challengeUser.getId().equals(challenge.getUserId())) return Optional.empty();
		GetFaceLivenessSessionResultsResponse result;
		try {
			result = rekognition.getFaceLivenessSessionResults(GetFaceLivenessSessionResultsRequest.builder().sessionId(sessionId).build());
		} catch (RuntimeException ex) { throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Biometric provider result is unavailable"); }
		String status = result.statusAsString();
		if ("IN_PROGRESS".equals(status) || "CREATED".equals(status)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Face liveness check is not complete");
		if (!"SUCCEEDED".equals(status) || result.confidence() == null || result.confidence() < livenessThreshold || result.referenceImage() == null || result.referenceImage().bytes() == null) {
			challenge.consume(); challenges.save(challenge); audit.save(new AuditEvent(challenge.getUserEmail(), "FACE_AUTH_FAILED", "liveness check failed")); return Optional.empty();
		}
		byte[] verifiedDocument = kyc.verifiedFaceReference(challenge.getUserEmail());
		boolean matches;
		try {
			var compared = rekognition.compareFaces(CompareFacesRequest.builder()
				.sourceImage(Image.builder().bytes(result.referenceImage().bytes()).build())
				.targetImage(Image.builder().bytes(SdkBytes.fromByteArray(verifiedDocument)).build())
				.similarityThreshold(similarityThreshold).qualityFilter(QualityFilter.AUTO).build());
			matches = compared.faceMatches().stream().anyMatch(face -> face.similarity() != null && face.similarity() >= similarityThreshold);
		} catch (RuntimeException ex) { throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Biometric face comparison failed"); }
		challenge.consume(); challenges.save(challenge);
		if (!matches) { audit.save(new AuditEvent(challenge.getUserEmail(), "FACE_AUTH_FAILED", "face comparison did not match")); return Optional.empty(); }
		audit.save(new AuditEvent(challenge.getUserEmail(), "FACE_AUTH_SUCCEEDED", ""));
		return Optional.of(auth.faceLogin(challenge.getUserEmail()));
	}
	private User eligibleUser(String email) {
		return users.findByEmail(email == null ? "" : email.trim().toLowerCase(java.util.Locale.ROOT))
			.filter(u -> u.isEnabled() && u.getRole() == User.Role.CUSTOMER && u.isFaceAuthEnabled())
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Face sign-in is unavailable"));
	}
}
