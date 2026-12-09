package com.example.fin.controller;

import com.example.fin.service.CashfreePaymentService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/webhooks/cashfree")
public class CashfreeWebhookController {
	private final CashfreePaymentService payments;
	public CashfreeWebhookController(CashfreePaymentService payments) { this.payments=payments; }
	@PostMapping
	@ResponseStatus(HttpStatus.OK)
	public void receive(@RequestBody byte[] rawBody,
			@RequestHeader(name="x-webhook-signature", required=false) String signature,
			@RequestHeader(name="x-webhook-timestamp", required=false) String timestamp) {
		payments.webhook(rawBody, signature, timestamp);
	}
}
