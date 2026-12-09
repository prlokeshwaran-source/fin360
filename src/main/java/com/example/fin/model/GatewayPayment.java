package com.example.fin.model;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("gateway_payments")
public class GatewayPayment {
	public enum Status { PENDING, COMPLETED, FAILED }
	@Id private String id;
	@Version private Long version;
	@Indexed private String customerId;
	@Indexed private String customerEmail;
	@Indexed private String providerOrderId;
	@Indexed private String providerPaymentId;
	private long amountSubunits;
	private String currency;
	private String paymentType;
	private String payee;
	private String reference;
	private Status status=Status.PENDING;
	private Instant createdAt=Instant.now();
	private Instant completedAt;
	protected GatewayPayment() {}
	public GatewayPayment(User customer, long amountSubunits, String currency, String paymentType, String payee, String reference) {
		this.customerId=customer.getId(); this.customerEmail=customer.getEmail(); this.amountSubunits=amountSubunits;
		this.currency=currency; this.paymentType=paymentType; this.payee=payee; this.reference=reference;
	}
	public String getId() { return id; } public String getCustomerId() { return customerId; }
	public String getCustomerEmail() { return customerEmail; }
	public String getProviderOrderId() { return providerOrderId; } public String getProviderPaymentId() { return providerPaymentId; }
	public long getAmountSubunits() { return amountSubunits; } public String getCurrency() { return currency; }
	public String getPaymentType() { return paymentType; } public String getPayee() { return payee; }
	public String getReference() { return reference; } public Status getStatus() { return status; }
	public Instant getCreatedAt() { return createdAt; } public Instant getCompletedAt() { return completedAt; }
	public void setProviderOrderId(String orderId) { this.providerOrderId=orderId; }
	public void setAmountSubunits(long amountSubunits) { this.amountSubunits=amountSubunits; }
	public void setStatus(Status status) { this.status=status; }
	public void complete(String paymentId) { if (status==Status.COMPLETED) return; providerPaymentId=paymentId; status=Status.COMPLETED; completedAt=Instant.now(); }
	public void fail(String paymentId) { if (status==Status.COMPLETED) return; providerPaymentId=paymentId; status=Status.FAILED; }
}
