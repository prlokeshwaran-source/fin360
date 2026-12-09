package com.example.fin.repository;
import com.example.fin.model.KycDocument;
import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;
public interface KycDocumentRepository extends MongoRepository<KycDocument, String> {
	List<KycDocument> findAllByOrderByUploadedAtDesc();
	List<KycDocument> findByUserEmailOrderByUploadedAtDesc(String email);
	List<KycDocument> findByUserId(String userId);
	boolean existsByUserIdAndStatus(String userId, KycDocument.Status status);
	boolean existsByUserEmailAndStatus(String email, KycDocument.Status status);
}
