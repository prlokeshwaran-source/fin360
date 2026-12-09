package com.example.fin.repository;
import com.example.fin.model.LoanApplication;
import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;
public interface LoanApplicationRepository extends MongoRepository<LoanApplication, String> {
	List<LoanApplication> findByApplicantEmailOrderByAppliedAtDesc(String email);
	List<LoanApplication> findAllByOrderByAppliedAtDesc();
}
