package com.example.fin.repository;
import com.example.fin.model.User;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;
public interface UserRepository extends MongoRepository<User, String> {
	boolean existsByEmail(String email);
	Optional<User> findByEmail(String email);
}
