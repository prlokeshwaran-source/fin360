package com.example.fin.repository;
import com.example.fin.model.RefreshToken;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;
public interface RefreshTokenRepository extends MongoRepository<RefreshToken, String> {
	Optional<RefreshToken> findByTokenHash(String tokenHash);
	java.util.List<RefreshToken> findByUserEmailAndRevokedAtIsNull(String userEmail);
}
