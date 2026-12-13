# Fin Banking API

REST API reference for the Spring Boot backend.

## Base URL and authentication

Local default base URL: `http://localhost:8080`. Prefix all paths below with this URL.

Except for registration, password login, face-login challenge/completion, refresh, logout, and the Cashfree webhook, endpoints require a bearer access token:

```http
Authorization: Bearer <accessToken>
Content-Type: application/json
```

Roles are `CUSTOMER`, `EMPLOYEE`, and `ADMIN`. Admins can use employee endpoints. Public self-registration is disabled. Admins create customer and employee accounts at `/api/admin/users`. The initial admin is seeded at startup if absent. Defaults are `admin@fin.local` / `Admin@12345`; configure `ADMIN_EMAIL` and `ADMIN_DEFAULT_PASSWORD` before deployment.

JSON timestamps are ISO-8601 UTC strings. IDs are MongoDB string IDs. Enums must match the uppercase values shown below. Errors use Spring's HTTP error response; common statuses are `400` invalid input, `401` missing/invalid authentication, `403` insufficient role, `404` missing resource, and `409` state conflict.

## Authentication

### `POST /api/auth/register` — public

Request:

```json
{"name":"Asha Rao","email":"asha@example.com","password":"StrongPassword123"}
```

Name is required (up to 100 characters); email must be valid; password must be 8–72 characters. Returns `201` and an authentication response.

### `POST /api/auth/login` — public

Request:

```json
{"email":"asha@example.com","password":"StrongPassword123"}
```

Returns `200` and the authentication response for administrators and employees. Customer password sign-in is always rejected; customers must be enabled for face sign-in and use the face flow below.

Authentication response:

```json
{
  "accessToken":"<jwt>",
  "tokenType":"Bearer",
  "expiresAt":"2026-12-08T10:15:00Z",
  "refreshToken":"<opaque-refresh-token>",
  "refreshExpiresAt":"2027-01-07T10:00:00Z",
  "user":{"id":"<user-id>","name":"Asha Rao","email":"asha@example.com","role":"CUSTOMER","faceAuthEnabled":false,"createdAt":"2026-12-08T10:00:00Z"}
}
```

### `POST /api/auth/refresh` — public, refresh token required

Request: `{"refreshToken":"<opaque-refresh-token>"}`. Returns a new authentication response; refresh tokens rotate.

### `POST /api/auth/logout` — public, refresh token required when supplied

Request: `{"refreshToken":"<opaque-refresh-token>"}`. Returns `204 No Content` and revokes that token. An empty body is accepted.

### `POST /api/auth/change-password` — any signed-in role

Request: `{"currentPassword":"StrongPassword123","newPassword":"AnotherStrong456"}`. Returns `204 No Content`. Changing the password revokes active refresh tokens; sign in again.

### `GET /api/auth/me` — any signed-in role

Returns the current user object shown under `user` in the authentication response.

### Face sign-in — public

1. `POST /api/auth/face/challenge` with `{"email":"asha@example.com"}` returns `{"sessionId":"<provider-session-id>","expiresAt":"..."}`. The customer must be enabled for face sign-in and have employee-verified KYC.
2. Complete the liveness check with the configured AWS Rekognition face-liveness client.
3. `POST /api/auth/face/complete` with `{"email":"asha@example.com","sessionId":"<provider-session-id>"}` returns an authentication response on a match.

## Customer APIs

All `/api/customer/**` routes require `CUSTOMER`.

| Method | Path | Request | Success |
|---|---|---|---|
| `GET` | `/api/customer/profile` | — | Customer profile JSON |
| `PUT` | `/api/customer/profile` | `{"name":"Asha Rao","dateOfBirth":"1995-04-12"}` | Updated profile JSON |
| `GET` | `/api/customer/accounts` | — | Array of account objects |
| `POST` | `/api/customer/accounts` | — | `200`, new account object |
| `PATCH` | `/api/customer/accounts/{accountId}/status` | `{"status":"CLOSED"}` | Updated account object |
| `POST` | `/api/customer/transfers` | See transfer example | Transaction object |
| `POST` | `/api/customer/payments` | See Cashfree example | `200`, checkout order/session |
| `POST` | `/api/customer/payments/verify` | `{"orderId":"<cashfree-order-id>"}` | Payment status object |
| `GET` | `/api/customer/payments` | — | Array of payment objects |
| `GET` | `/api/customer/transactions` | — | Array of transaction objects |
| `GET` | `/api/customer/transactions/statement` | — | CSV download |
| `POST` | `/api/customer/loans` | See loan example | Loan application object |
| `GET` | `/api/customer/loans` | — | Array of loan objects |
| `GET` | `/api/customer/beneficiaries` | — | Array of beneficiary objects |
| `POST` | `/api/customer/beneficiaries` | See beneficiary example | `201`, beneficiary object |
| `DELETE` | `/api/customer/beneficiaries/{id}` | — | `204 No Content` |
| `GET` | `/api/customer/disputes` | — | Array of dispute objects |
| `POST` | `/api/customer/disputes` | See dispute example | `201`, dispute object |
| `GET` | `/api/customer/notifications` | — | Array of notification objects |
| `PATCH` | `/api/customer/notifications/{id}/read` | — | Updated notification object |

Account status values: `ACTIVE`, `FROZEN`, `CLOSED`. A customer can close their own account if its balance is zero; only bank staff/admin can reactivate a frozen account.

Transfer request:

```json
{"fromAccount":"1012345678901234","toAccount":"1098765432109876","amount":250.00}
```

Transfers currently require both account numbers to belong to accounts in this banking database. Amount must be positive, at most two decimal places, and no more than 1,000,000,000.

Cashfree payment request:

```json
{"paymentType":"BILL","payee":"City Electric","reference":"Bill 2026-104","amount":499.00,"customerPhone":"9876543210"}
```

`paymentType` is `UPI`, `BILL`, or `OTHER`. Example response:

```json
{
  "paymentId":"<internal-id>",
  "orderId":"<cashfree-order-id>",
  "paymentSessionId":"<cashfree-payment-session-id>",
  "amount":499.00,
  "currency":"INR",
  "status":"PENDING",
  "returnUrl":"https://www.cashfree.com/devstudio/preview/pg/web/checkout?order_id=<cashfree-order-id>"
}
```

Use `paymentSessionId` with the Cashfree sandbox checkout client. After checkout, call `/payments/verify` with the returned order ID. Payment statuses: `PENDING`, `COMPLETED`, `FAILED`.

Loan application:

```json
{"principal":50000.00,"termMonths":24,"purpose":"Home repairs"}
```

Principal is positive and up to 1,000,000,000; term is 1–360 months; purpose is required (up to 300 characters). Loan status: `PENDING`, `APPROVED`, `REJECTED`.

Beneficiary request:

```json
{"name":"Ravi Kumar","accountNumber":"987654321012","bankName":"Example Bank"}
```

Dispute request:

```json
{"transactionId":"<owned-transaction-id>","category":"Incorrect amount","description":"The debit amount differs from my receipt."}
```

Only transactions owned by the signed-in customer can be disputed. Dispute status: `OPEN`, `UNDER_REVIEW`, `RESOLVED`, `REJECTED`.

## Customer KYC APIs

KYC routes use `/api/kyc` and require `CUSTOMER`.

| Method | Path | Request | Success |
|---|---|---|---|
| `PUT` | `/api/kyc/profile` | `{"name":"Asha Rao","dateOfBirth":"1995-04-12"}` | `204 No Content` |
| `POST` | `/api/kyc/upload` | Multipart fields `documentType` and `file` | `201`, KYC document view |
| `GET` | `/api/kyc/me` | — | Array of customer KYC views |

Document types: `PASSPORT`, `NATIONAL_ID`, `DRIVERS_LICENSE`, `RESIDENCE_PERMIT`. Upload accepts JPEG/PNG images up to 5 MB. Initial verification status is `MANUAL_REVIEW`; OCR matching is advisory and an employee must make the verification decision.

## Employee APIs

Administrators manage user roles and customer face sign-in through `/api/admin/users` and `/api/admin/users/{id}`. Face sign-in can be enabled only after employee-verified KYC. `GET /api/admin/face-auth-events` shows face challenge, success, and failure events for monitoring.

These routes require `EMPLOYEE` or `ADMIN`.

| Method | Path | Request | Success |
|---|---|---|---|
| `GET` | `/api/employee/kyc` | — | All KYC document views |
| `GET` | `/api/employee/kyc/{id}/document` | — | KYC file bytes |
| `PATCH` | `/api/employee/kyc/{id}/decision` | See KYC decision | Updated KYC view |
c| `PATCH` | `/api/employee/loans/{id}/decision` | See loan decision | Updated loan view |
| `POST` | `/api/employee/accounts/{accountNumber}/deposits` | `{"amount":1000.00}` | Transaction object |
| `GET` | `/api/employee/disputes` | — | Array of disputes |
| `PATCH` | `/api/employee/disputes/{id}/decision` | See dispute decision | Updated dispute |
| `GET` | `/api/employee/transactions/investigations` | — | Flagged/failed transactions |
| `PATCH` | `/api/employee/transactions/{id}/investigation` | See investigation decision | Updated transaction |

KYC decision:

```json
{"status":"VERIFIED","rejectionReason":null,"reviewNote":"Identity document checked"}
```

KYC status values: `VERIFIED`, `REJECTED`, `MANUAL_REVIEW` (not `PENDING`). Rejection requires a reason.

Loan decision:

```json
{"status":"APPROVED","reason":"Income verified","annualInterestRate":10.5}
```

Loan decision status is `APPROVED` or `REJECTED`. Interest rate is optional and must be 0–100 when supplied for approval.

Dispute decision:

```json
{"status":"UNDER_REVIEW","resolution":null}
```

Use `UNDER_REVIEW`, `RESOLVED`, or `REJECTED`. A resolution (up to 1,000 characters) is required for `RESOLVED` or `REJECTED`.

Transaction investigation:

```json
{"status":"ESCALATED","notes":"Review transfer pattern with fraud team."}
```

Investigation status is `OPEN`, `CLEARED`, or `ESCALATED`; notes are required.

## Admin APIs

All `/api/admin/**` routes require `ADMIN`.

| Method | Path | Request | Success |
|---|---|---|---|
| `GET` | `/api/admin/users` | — | Array of users |
| `POST` | `/api/admin/users` | See create-user example | User object |
| `PATCH` | `/api/admin/users/{id}` | See user update | Updated user |
| `GET` | `/api/admin/accounts` | — | Array of accounts |
| `PATCH` | `/api/admin/accounts/{id}` | `{"status":"FROZEN"}` | Updated account |
| `GET` | `/api/admin/transactions` | — | Array of transactions |
| `GET` | `/api/admin/fraud` or `/api/admin/fraud-alerts` | — | Suspicious transactions |
| `GET` | `/api/admin/fraud/analysis` or `/api/admin/fraud-alerts/analysis` | — | Gemini triage summary |
| `GET` | `/api/admin/reports` or `/api/admin/reports/summary` | — | Financial count/balance summary |
| `GET` | `/api/admin/reports/ai-summary` | — | Gemini audit/report summary |
| `GET` | `/api/admin/audit` or `/api/admin/reports/audit` | — | Audit events |

Create an employee:

```json
{"user":{"name":"Ravi Kumar","email":"ravi.employee@example.com","password":"StrongPassword123"},"role":"EMPLOYEE"}
```

`role` can be `CUSTOMER` or `EMPLOYEE`; admin creation/promotion is intentionally excluded from this endpoint. Update a user with any supplied subset of:

```json
{"role":"EMPLOYEE","enabled":true,"faceAuthEnabled":false}
```

Face sign-in can only be enabled for a customer with a verified KYC document. Account status is `ACTIVE`, `FROZEN`, or `CLOSED`.

## Cashfree webhook

### `POST /api/webhooks/cashfree` — Cashfree server

Configure this URL in the Cashfree sandbox webhook settings. Send the raw Cashfree JSON payload and headers `x-webhook-signature` and `x-webhook-timestamp`. The backend validates the HMAC signature using `CASHFREE_WEBHOOK_SECRET`, then updates the matching payment. Valid events return `200` with an empty body.

## Configuration notes

- Set `MONGODB_URI` to a MongoDB replica-set or Atlas connection string. Multi-document banking transactions need replica-set transaction support.
- Set `CASHFREE_CLIENT_ID`, `CASHFREE_CLIENT_SECRET`, and `CASHFREE_WEBHOOK_SECRET` for sandbox payments.
- `CASHFREE_RETURN_URL` defaults to the supplied Cashfree DevStudio checkout URL template; `__ORDER_ID__` is replaced with each generated order ID.
- `KYC_ENCRYPTION_KEY` must be Base64 encoding of a 32-byte key. KYC document bytes are encrypted before being stored in MongoDB GridFS.
- Gemini report/fraud analysis requires `GEMINI_API_KEY`. Face liveness requires the configured AWS Rekognition credentials and region.
