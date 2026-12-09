package com.example.fin.repository;
import com.example.fin.model.BankTransaction;
import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;
public interface BankTransactionRepository extends MongoRepository<BankTransaction, String> {
	long countBySuspiciousTrue();
	List<BankTransaction> findBySuspiciousTrueOrderByCreatedAtDesc();
	List<BankTransaction> findBySuspiciousTrueOrStatusOrderByCreatedAtDesc(boolean suspicious, BankTransaction.Status status);
	List<BankTransaction> findByAccountIdOrderByCreatedAtDesc(String accountId);
}
