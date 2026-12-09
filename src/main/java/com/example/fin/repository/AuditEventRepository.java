package com.example.fin.repository;
import com.example.fin.model.AuditEvent;
import org.springframework.data.mongodb.repository.MongoRepository;
public interface AuditEventRepository extends MongoRepository<AuditEvent, String> {}
