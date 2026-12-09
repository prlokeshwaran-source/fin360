package com.example.fin.repository;
import com.example.fin.model.GatewayPayment;
import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;
public interface GatewayPaymentRepository extends MongoRepository<GatewayPayment, String> {
	Optional<GatewayPayment> findByProviderOrderIdAndCustomerEmail(String orderId, String email);
	Optional<GatewayPayment> findByProviderOrderId(String orderId);
	List<GatewayPayment> findByCustomerEmailOrderByCreatedAtDesc(String email);
}
