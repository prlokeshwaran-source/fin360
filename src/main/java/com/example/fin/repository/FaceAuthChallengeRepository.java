package com.example.fin.repository;
import com.example.fin.model.FaceAuthChallenge;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;
public interface FaceAuthChallengeRepository extends MongoRepository<FaceAuthChallenge, String> {
	long countByUserEmailAndCreatedAtAfter(String email, Instant after);
	Optional<FaceAuthChallenge> findBySessionIdAndUserEmailIgnoreCase(String sessionId, String email);
}
