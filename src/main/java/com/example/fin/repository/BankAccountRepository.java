package com.example.fin.repository;
import com.example.fin.model.BankAccount;
import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;
public interface BankAccountRepository extends MongoRepository<BankAccount, String> {
	List<BankAccount> findByOwnerEmailOrderByCreatedAtDesc(String email);
	Optional<BankAccount> findByAccountNumber(String accountNumber);
	Optional<BankAccount> findByAccountNumberAndOwnerEmail(String accountNumber, String email);
	boolean existsByAccountNumber(String accountNumber);
}
