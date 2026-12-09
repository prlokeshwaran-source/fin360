package com.example.fin.repository;

import com.example.fin.model.Beneficiary;
import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface BeneficiaryRepository extends MongoRepository<Beneficiary, String> {
	List<Beneficiary> findByCustomerEmailOrderByCreatedAtDesc(String email);
	Optional<Beneficiary> findByIdAndCustomerEmail(String id, String email);
	boolean existsByCustomerEmailAndAccountNumber(String email, String accountNumber);
}
