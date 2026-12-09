package com.example.fin.repository;

import com.example.fin.model.Dispute;
import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface DisputeRepository extends MongoRepository<Dispute, String> {
	List<Dispute> findByCustomerEmailOrderByCreatedAtDesc(String email);
	List<Dispute> findAllByOrderByCreatedAtDesc();
	Optional<Dispute> findByIdAndCustomerEmail(String id, String email);
}
