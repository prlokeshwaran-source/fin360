package com.example.fin.repository;

import com.example.fin.model.Notification;
import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface NotificationRepository extends MongoRepository<Notification, String> {
	List<Notification> findByCustomerEmailOrderByCreatedAtDesc(String email);
	Optional<Notification> findByIdAndCustomerEmail(String id, String email);
}
