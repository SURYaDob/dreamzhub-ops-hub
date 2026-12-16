package com.dreamzhub.ops.service;

import com.dreamzhub.ops.exception.BadRequestException;
import com.dreamzhub.ops.exception.NotFoundException;
import com.dreamzhub.ops.model.Order;
import com.dreamzhub.ops.model.OrderStatus;
import com.dreamzhub.ops.model.PaymentMethod;
import com.dreamzhub.ops.model.PaymentStatus;
import com.dreamzhub.ops.repository.OrderRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class WebhookService {

    private final OrderRepository orderRepository;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;
    private final String webhookSecret;

    public WebhookService(OrderRepository orderRepository,
                          AuditService auditService,
                          NotificationService notificationService,
                          ObjectMapper objectMapper,
                          @Value("${app.razorpay.webhook-secret}") String webhookSecret) {
        this.orderRepository = orderRepository;
        this.auditService = auditService;
        this.notificationService = notificationService;
        this.objectMapper = objectMapper;
        this.webhookSecret = webhookSecret;
    }

    @Transactional
    public Map<String, String> handleRazorpayWebhook(String rawBody, String signature) {
        verifySignature(rawBody, signature);
        JsonNode root;
        try {
            root = objectMapper.readTree(rawBody);
        } catch (Exception ex) {
            throw new BadRequestException("Webhook body is not valid JSON");
        }
        String event = root.path("event").asText("");
        Map<String, String> result = new LinkedHashMap<>();

        if ("payment.captured".equals(event)) {
            JsonNode entity = root.path("payload").path("payment").path("entity");
            String paymentId = entity.path("id").asText("");
            String orderReference = entity.path("order_id").asText("");
            long amountPaise = entity.path("amount").asLong(-1);
            Order order = orderRepository.findByOrderNumberIgnoreCase(orderReference)
                    .orElseThrow(() -> new NotFoundException("Order not found for payment reference: " + orderReference));

            if (order.getPaymentMethod() == PaymentMethod.COD) {
                throw new BadRequestException("COD orders are paid on delivery");
            }
            if (order.getStatus() == OrderStatus.CANCELLED) {
                throw new BadRequestException("Order is cancelled");
            }
            if (order.getPaymentStatus() == PaymentStatus.PAID) {
                result.put("status", "already_processed");
                return result;
            }
            long expectedPaise = order.getTotalAmount().multiply(BigDecimal.valueOf(100)).longValueExact();
            if (amountPaise > 0 && amountPaise != expectedPaise) {
                throw new BadRequestException("Payment amount does not match order total");
            }

            order.setPaymentStatus(PaymentStatus.PAID);
            order.setUpdatedAt(LocalDateTime.now());
            orderRepository.save(order);
            auditService.record("PAYMENT_CAPTURED", "ORDER", order.getId(),
                    "Order " + order.getOrderNumber() + ", payment " + paymentId + ", amount " + order.getTotalAmount());
            notificationService.sendToCustomer(order.getCustomer(),
                    "Payment of Rs." + order.getTotalAmount() + " received for order " + order.getOrderNumber() + ".");
            result.put("status", "ok");
            return result;
        }

        if ("payment.failed".equals(event)) {
            JsonNode entity = root.path("payload").path("payment").path("entity");
            String orderReference = entity.path("order_id").asText("");
            Order order = orderRepository.findByOrderNumberIgnoreCase(orderReference)
                    .orElseThrow(() -> new NotFoundException("Order not found for payment reference: " + orderReference));
            if (order.getPaymentStatus() == PaymentStatus.PENDING) {
                order.setPaymentStatus(PaymentStatus.FAILED);
                order.setUpdatedAt(LocalDateTime.now());
                orderRepository.save(order);
                auditService.record("PAYMENT_FAILED", "ORDER", order.getId(),
                        "Order " + order.getOrderNumber() + ", payment failed");
                notificationService.sendToCustomer(order.getCustomer(),
                        "Payment failed for order " + order.getOrderNumber() + ". Please try again.");
            }
            result.put("status", "ok");
            return result;
        }

        result.put("status", "ignored");
        return result;
    }

    private void verifySignature(String rawBody, String signature) {
        if (signature == null || signature.isBlank()) {
            throw new BadRequestException("Missing webhook signature");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] computed = mac.doFinal(rawBody.getBytes(StandardCharsets.UTF_8));
            byte[] provided = hexToBytes(signature.trim());
            if (!MessageDigest.isEqual(computed, provided)) {
                throw new BadRequestException("Invalid webhook signature");
            }
        } catch (NoSuchAlgorithmException | InvalidKeyException ex) {
            throw new IllegalStateException("Could not verify webhook signature", ex);
        }
    }

    private byte[] hexToBytes(String hex) {
        if (hex.length() % 2 != 0 || hex.isEmpty()) {
            throw new BadRequestException("Invalid webhook signature");
        }
        byte[] bytes = new byte[hex.length() / 2];
        for (int i = 0; i < hex.length(); i += 2) {
            int high = Character.digit(hex.charAt(i), 16);
            int low = Character.digit(hex.charAt(i + 1), 16);
            if (high < 0 || low < 0) {
                throw new BadRequestException("Invalid webhook signature");
            }
            bytes[i / 2] = (byte) ((high << 4) + low);
        }
        return bytes;
    }
}
