<div align="center">

# DreamzHub Operations Hub — E-commerce Back Office

**Spring Boot 3 · Spring Security · JWT · JPA/Hibernate · H2 & MySQL · Vanilla JavaScript · Docker**

A back-office system for DreamzHub that manages orders, cash on delivery, online payments, shipping, returns, refunds, inventory and customer support tickets.

[![Java](https://img.shields.io/badge/Java-17-orange?style=for-the-badge&logo=openjdk)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.2.5-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Testing](https://img.shields.io/badge/Tests-9%20passing-brightgreen?style=for-the-badge&logo=junit5)](https://junit.org/junit5/)
[![Docker](https://img.shields.io/badge/Docker-ready-2496ED?style=for-the-badge&logo=docker&logoColor=white)](Dockerfile)
[![Swagger](https://img.shields.io/badge/API%20Docs-Swagger-85EA2D?style=for-the-badge&logo=swagger&logoColor=black)](http://localhost:8080/swagger-ui.html)

</div>

---

## Features

### Orders
- Create orders for a customer with multiple product lines
- Cash on delivery (COD) and prepaid (UPI, card, net banking) payment methods
- Automatic stock deduction and free shipping above Rs.499
- Order status pipeline: `PLACED` → `PACKED` → `SHIPPED` → `DELIVERED`
- Cancel orders from `PLACED` or `PACKED` with automatic stock restore
- Shipping details with courier name and tracking number
- COD collected automatically when an order is delivered

### Payments
- Razorpay webhook endpoint with HMAC-SHA256 signature verification
- Prepaid orders move to `PAID` on a verified `payment.captured` event
- Failed payments are recorded as `FAILED`
- Amount is checked against the order total

### Returns and refunds
- Return requests can be raised only on delivered orders
- One active return per order
- Status flow: `REQUESTED` → `APPROVED` → `RECEIVED` → `REFUNDED` or `REJECTED`
- Refund restores stock, marks the order `RETURNED` and the payment `REFUNDED`
- Full audit trail and customer notification at every step

### Inventory
- Product catalogue with SKU, category, price, stock and low-stock threshold
- Stock adjustments with reason and audit log
- Low-stock and out-of-stock views for the dashboard
- Soft delete (deactivate) keeps order history intact

### Customers and support
- Customer directory with search
- Support tickets with priority, status and assignee
- Conversation thread on each ticket with automatic status changes
- Ticket statuses: `OPEN`, `IN_PROGRESS`, `RESOLVED`, `CLOSED`

### Platform
- JWT authentication with roles `ADMIN`, `STAFF`, `SUPPORT`
- Method-level security with `@PreAuthorize`
- Audit log for every important action (admin only)
- Dashboard with revenue, COD, low stock, top products and a 7-day chart
- Swagger/OpenAPI docs at `/swagger-ui.html`

### Reconciliation
- Import courier COD remittances, payment settlements and refund statements from CSV
- Preview valid and invalid rows before commit, with rejected-row export
- Match by reference and amount, flag amount mismatches and unmatched statement rows
- Manual resolve and reopen exceptions with reason and actor audit
- Filter, view and export reconciliation records and import batch history
- H2 in-memory database for local demo, MySQL profile for production
- Demo data seeder for quick testing
- Dockerfile and Docker Compose (app + MySQL 8)

---

## Tech Stack

| Layer | Technology |
|-------|------------|
| Language | Java 17 |
| Backend | Spring Boot 3.2.5, Spring MVC, Spring Security, Spring Data JPA, Hibernate |
| Auth | JWT (jjwt 0.11.5), BCrypt, method security |
| Database | H2 (local/test), MySQL 8 (production profile) |
| API docs | springdoc-openapi / Swagger UI |
| Frontend | HTML5, CSS3, Vanilla JavaScript (single-page app served by Spring Boot) |
| Testing | JUnit 5, MockMvc, AssertJ/Hamcrest |
| Build & run | Maven wrapper, Docker, Docker Compose |

---

## Run Locally

**Requirements:** Java 17+ (Maven wrapper is included).

```bash
# Windows
mvnw.cmd spring-boot:run

# macOS / Linux
./mvnw spring-boot:run
```

Open **http://localhost:8080** and **http://localhost:8080/swagger-ui.html** for API docs.

### Demo accounts (seeded on first start)

| Role | Email | Password |
|------|-------|----------|
| Admin | `admin@demo.com` | `Password@123` |
| Staff | `staff@demo.com` | `Password@123` |
| Support | `support@demo.com` | `Password@123` |

---

## Run Tests

```bash
./mvnw test
```

The suite has **6 tests**: context load, auth flow, order flow, support flow.

---

## Run with Docker (App + MySQL)

```bash
docker compose up --build
```

The app starts on **http://localhost:8080** with the `mysql` profile.

### Environment variables

| Variable | Default | Description |
|----------|---------|-------------|
| `JWT_SECRET` | dev-only value in `application.yml` | HMAC secret, at least 32 bytes |
| `APP_JWT_EXPIRATION_MS` | `86400000` | Token lifetime |
| `RAZORPAY_WEBHOOK_SECRET` | dev value in `application.yml` | Secret used to verify Razorpay webhooks |
| `CORS_ORIGINS` | `http://localhost:5173,http://localhost:3000` | Extra allowed origins |
| `APP_SEED` | `true` (H2), `false` (MySQL) | Load demo data |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | local MySQL defaults | MySQL connection for the `mysql` profile |

---

## Render Deployment

The `render.yaml` Blueprint deploys the Dockerfile as a free web service with `APP_SEED=true` and generated `JWT_SECRET` and `RAZORPAY_WEBHOOK_SECRET`. Health check path is `/api/health`.

---

## Author

**Suraj Dobale** — Full Stack Java Developer
[Portfolio](https://SURYaDob.github.io/resume-portfolio) · [GitHub](https://github.com/SURYaDob) · [LinkedIn](https://www.linkedin.com/in/suraj-dobale-b713b91a6/)
