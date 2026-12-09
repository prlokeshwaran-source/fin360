package com.example.fin.service;

import com.example.fin.model.AuditEvent;
import com.example.fin.model.GatewayPayment;
import com.example.fin.model.User;
import com.example.fin.repository.AuditEventRepository;
import com.example.fin.repository.GatewayPaymentRepository;
import com.example.fin.repository.UserRepository;
import com.example.fin.repository.NotificationRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class CashfreePaymentService {
	public enum PaymentType { UPI, BILL, OTHER }
	public record CreatePaymentRequest(PaymentType paymentType, String payee, String reference, BigDecimal amount, String customerPhone) {}
	public record CheckoutOrder(String paymentId, String orderId, String paymentSessionId, BigDecimal amount, String currency, String status, String returnUrl) {}
	public record CheckoutVerification(String orderId) {}
	public record PaymentView(String id, String orderId, String paymentId, BigDecimal amount, String currency,
		PaymentType paymentType, String payee, String reference, GatewayPayment.Status status, Instant createdAt, Instant completedAt) {}
	private final UserRepository users;
	private final GatewayPaymentRepository payments;
	private final AuditEventRepository audit;
	private final NotificationRepository notifications;
	private final ObjectMapper mapper;
	private final String clientId, clientSecret, webhookSecret, apiVersion, baseUrl, returnUrlTemplate;
	private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
	public CashfreePaymentService(UserRepository users, GatewayPaymentRepository payments, AuditEventRepository audit, NotificationRepository notifications,
			ObjectMapper mapper, @Value("${app.cashfree.client-id:}") String clientId,
			@Value("${app.cashfree.client-secret:}") String clientSecret,
			@Value("${app.cashfree.webhook-secret:}") String webhookSecret,
			@Value("${app.cashfree.api-version:2025-01-01}") String apiVersion,
			@Value("${app.cashfree.sandbox-base-url:https://sandbox.cashfree.com/pg}") String baseUrl,
			@Value("${app.cashfree.return-url:https://www.cashfree.com/devstudio/preview/pg/web/checkout?order_id=__ORDER_ID__}") String returnUrlTemplate) {
		this.users=users; this.payments=payments; this.audit=audit; this.notifications=notifications; this.mapper=mapper;
		this.clientId=clientId; this.clientSecret=clientSecret; this.webhookSecret=webhookSecret;
		this.apiVersion=apiVersion; this.baseUrl=baseUrl.replaceAll("/+$", ""); this.returnUrlTemplate=returnUrlTemplate;
	}
	public CheckoutOrder createOrder(String email, CreatePaymentRequest request) {
		configuration();
		if (request == null || request.paymentType() == null || request.payee() == null || request.payee().isBlank() || request.payee().trim().length() > 150
				|| (request.reference() != null && request.reference().length() > 300)) throw bad("Payment type and payee are required; reference must be at most 300 characters");
		if (request.amount() == null || request.amount().scale() > 2 || request.amount().compareTo(BigDecimal.ONE) < 0
				|| request.amount().compareTo(new BigDecimal("10000000")) > 0) throw bad("Sandbox payment must be from INR 1 to INR 10,000,000 with at most 2 decimal places");
		if (request.customerPhone() == null || !request.customerPhone().matches("[0-9]{10,15}")) throw bad("A valid customer phone number is required by Cashfree");
		User customer = users.findByEmail(email).filter(u -> u.isEnabled() && u.getRole() == User.Role.CUSTOMER)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Customer access required"));
		GatewayPayment payment = payments.save(new GatewayPayment(customer, 0, "INR", request.paymentType().name(),
			request.payee().trim(), request.reference() == null ? null : request.reference().trim()));
		String orderId = "fin_" + java.util.UUID.randomUUID().toString().replace("-", "");
		BigDecimal amount = request.amount().setScale(2, RoundingMode.UNNECESSARY);
		String returnUrl = returnUrlTemplate.replace("__ORDER_ID__", orderId);
		ObjectNode customerNode = mapper.createObjectNode().put("customer_id", customer.getId())
			.put("customer_phone", request.customerPhone()).put("customer_email", customer.getEmail());
		ObjectNode body = mapper.createObjectNode().put("order_id", orderId).put("order_amount", amount)
			.put("order_currency", "INR").set("customer_details", customerNode);
		body.putObject("order_meta").put("return_url", returnUrl);
		body.put("order_note", request.paymentType().name()+" payment to "+request.payee().trim());
		JsonNode result = call("POST", "/orders", body);
		String returnedId = result.path("order_id").asText("");
		String paymentSessionId = result.path("payment_session_id").asText("");
		if (!orderId.equals(returnedId) || paymentSessionId.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Cashfree returned an invalid order response");
		payment.setProviderOrderId(orderId);
		payment.setAmountSubunits(amount.movePointRight(2).longValueExact());
		payments.save(payment);
		audit.save(new AuditEvent(email, "PAYMENT_ORDER_CREATED", "paymentId=" + payment.getId()));
		return new CheckoutOrder(payment.getId(), orderId, paymentSessionId, amount, "INR", payment.getStatus().name(), returnUrl);
	}
	public PaymentView verifyCheckout(String email, CheckoutVerification request) {
		configuration();
		if (request == null || blank(request.orderId())) throw bad("Cashfree orderId is required");
		GatewayPayment payment = payments.findByProviderOrderIdAndCustomerEmail(request.orderId(), email)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment order not found"));
		if (payment.getStatus() == GatewayPayment.Status.COMPLETED) return view(payment);
		JsonNode providerPayments = call("GET", "/orders/" + pathSegment(payment.getProviderOrderId()) + "/payments", null);
		boolean hasPending = false, hasFailure = false;
		for (JsonNode p : providerPayments) {
			if (p.path("order_id").asText().equals(payment.getProviderOrderId())
					&& p.path("payment_amount").decimalValue().compareTo(BigDecimal.valueOf(payment.getAmountSubunits(), 2)) == 0
					&& payment.getCurrency().equals(p.path("payment_currency").asText())) {
				String status = p.path("payment_status").asText();
				String cfPaymentId = p.path("cf_payment_id").asText("");
				if ("SUCCESS".equals(status)) { boolean wasCompleted = payment.getStatus() == GatewayPayment.Status.COMPLETED; payment.complete(cfPaymentId); if (!wasCompleted) notifyPayment(payment); break; }
				if ("PENDING".equals(status) || "NOT_ATTEMPTED".equals(status)) hasPending=true;
				else if (!cfPaymentId.isBlank()) { payment.fail(cfPaymentId); hasFailure=true; }
			}
		}
		if (payment.getStatus() != GatewayPayment.Status.COMPLETED && hasPending) payment.setStatus(GatewayPayment.Status.PENDING);
		else if (payment.getStatus() != GatewayPayment.Status.COMPLETED && hasFailure) payment.setStatus(GatewayPayment.Status.FAILED);
		payments.save(payment);
		audit.save(new AuditEvent(email, "PAYMENT_VERIFIED_" + payment.getStatus(), "paymentId=" + payment.getId()));
		return view(payment);
	}
	@Transactional(readOnly = true) public java.util.List<PaymentView> list(String email) {
		return payments.findByCustomerEmailOrderByCreatedAtDesc(email).stream().map(this::view).toList();
	}
	public void webhook(byte[] rawBody, String signature, String timestamp) {
		if (webhookSecret == null || webhookSecret.isBlank()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Cashfree webhook is not configured");
		if (rawBody == null || blank(timestamp) || !validWebhook(rawBody, timestamp, signature)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Webhook signature is invalid");
		try {
			JsonNode root=mapper.readTree(rawBody), data=root.path("data"), order=data.path("order"), p=data.path("payment");
			String orderId=order.path("order_id").asText(""), paymentId=p.path("cf_payment_id").asText("");
			if (orderId.isBlank() || paymentId.isBlank()) return;
			GatewayPayment payment=payments.findByProviderOrderId(orderId).orElse(null);
			if (payment==null || order.path("order_amount").decimalValue().compareTo(BigDecimal.valueOf(payment.getAmountSubunits(), 2)) != 0
					|| !payment.getCurrency().equals(order.path("order_currency").asText())) return;
			String status=p.path("payment_status").asText();
			if ("SUCCESS".equals(status)) { boolean wasCompleted = payment.getStatus() == GatewayPayment.Status.COMPLETED; payment.complete(paymentId); if (!wasCompleted) notifyPayment(payment); }
			else if ("FAILED".equals(status) || "USER_DROPPED".equals(status)) payment.fail(paymentId);
			payments.save(payment);
		} catch (Exception ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Webhook payload is invalid"); }
	}
	private JsonNode call(String method, String path, JsonNode body) {
		try {
			HttpRequest.Builder b=HttpRequest.newBuilder().uri(URI.create(baseUrl+path)).timeout(Duration.ofSeconds(25))
				.header("x-client-id",clientId).header("x-client-secret",clientSecret).header("x-api-version",apiVersion)
				.header("Accept","application/json").header("Content-Type","application/json");
			if ("POST".equals(method)) b.POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body))); else b.GET();
			HttpResponse<String> response=client.send(b.build(),HttpResponse.BodyHandlers.ofString());
			if(response.statusCode()<200||response.statusCode()>=300) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"Cashfree request failed (HTTP "+response.statusCode()+")");
			return mapper.readTree(response.body());
		} catch(ResponseStatusException ex){throw ex;}
		catch(InterruptedException ex){Thread.currentThread().interrupt();throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT,"Cashfree request was interrupted");}
		catch(Exception ex){throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"Could not complete Cashfree request");}
	}
	private void configuration() {
		if(clientId==null||clientId.isBlank()||clientSecret==null||clientSecret.isBlank()||!baseUrl.startsWith("https://sandbox.cashfree.com/pg"))
			throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Cashfree sandbox is not configured; set CASHFREE_CLIENT_ID and CASHFREE_CLIENT_SECRET");
	}
	private boolean validWebhook(byte[] rawBody,String timestamp,String signature) {
		if(blank(signature))return false;
		try { Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
			byte[] expected=mac.doFinal((timestamp+new String(rawBody,StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8));
			return MessageDigest.isEqual(expected,Base64.getDecoder().decode(signature));
		}catch(Exception ex){return false;}
	}
	private PaymentView view(GatewayPayment p){return new PaymentView(p.getId(),p.getProviderOrderId(),p.getProviderPaymentId(),BigDecimal.valueOf(p.getAmountSubunits(),2),p.getCurrency(),PaymentType.valueOf(p.getPaymentType()),p.getPayee(),p.getReference(),p.getStatus(),p.getCreatedAt(),p.getCompletedAt());}
	private void notifyPayment(GatewayPayment payment) { notifications.save(new com.example.fin.model.Notification(payment.getCustomerEmail(), "PAYMENT", "Cashfree payment completed", payment.getId())); }
	private String pathSegment(String value){if(value==null||!value.matches("[A-Za-z0-9_-]{3,50}"))throw bad("Invalid Cashfree order ID");return value;}
	private boolean blank(String s){return s==null||s.isBlank();}
	private ResponseStatusException bad(String m){return new ResponseStatusException(HttpStatus.BAD_REQUEST,m);}
}
