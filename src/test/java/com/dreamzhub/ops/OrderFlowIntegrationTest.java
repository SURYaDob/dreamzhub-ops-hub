package com.dreamzhub.ops;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrderFlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    private String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private long createProduct(String token, String sku, int stock) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sku", sku,
                                "name", "Test Product " + sku,
                                "category", "Electronics",
                                "price", 1000,
                                "stock", stock,
                                "lowStockThreshold", 3))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private long createCustomer(String token) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/customers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Test Customer",
                                "phone", "9999999999",
                                "email", unique("cust") + "@example.com",
                                "city", "Nagpur",
                                "address", "Test address"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private long createOrder(String token, long customerId, long productId, int qty, String paymentMethod) throws Exception {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("productId", productId);
        item.put("quantity", qty);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("customerId", customerId);
        body.put("paymentMethod", paymentMethod);
        body.put("items", new Object[]{item});
        MvcResult result = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private String orderNumber(long orderId, String token) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/orders/" + orderId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("orderNumber").asText();
    }

    private String hmacSha256Hex(String secret, String body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] digest = mac.doFinal(body.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : digest) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    @Test
    void fullOrderFlow() throws Exception {
        String staffToken = login("staff@demo.com", "Password@123");
        String supportToken = login("support@demo.com", "Password@123");
        String sku = unique("SKU");
        long productId = createProduct(staffToken, sku, 10);
        long customerId = createCustomer(staffToken);

        // COD order, 3 units
        long orderId = createOrder(staffToken, customerId, productId, 3, "COD");
        String number = orderNumber(orderId, staffToken);

        mockMvc.perform(get("/api/products/" + productId)
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stock").value(7));

        mockMvc.perform(get("/api/orders")
                        .header("Authorization", "Bearer " + staffToken)
                        .param("q", number))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].totalAmount").value(3000.00));

        mockMvc.perform(get("/api/orders/" + orderId)
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PLACED"))
                .andExpect(jsonPath("$.paymentStatus").value("PENDING"))
                .andExpect(jsonPath("$.codAmount").value(3000.00));

        // pack
        mockMvc.perform(patch("/api/orders/" + orderId + "/status")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "PACKED"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PACKED"));

        // ship without courier -> 400
        mockMvc.perform(patch("/api/orders/" + orderId + "/status")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "SHIPPED"))))
                .andExpect(status().isBadRequest());

        // ship with courier + tracking
        mockMvc.perform(patch("/api/orders/" + orderId + "/status")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "SHIPPED",
                                "courier", "Delhivery",
                                "trackingNumber", "DL123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHIPPED"))
                .andExpect(jsonPath("$.courier").value("Delhivery"))
                .andExpect(jsonPath("$.trackingNumber").value("DL123"));

        // deliver -> COD paid
        mockMvc.perform(patch("/api/orders/" + orderId + "/status")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "DELIVERED"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED"))
                .andExpect(jsonPath("$.paymentStatus").value("PAID"));

        // prepaid order
        long prepaidOrderId = createOrder(staffToken, customerId, productId, 1, "UPI");
        String prepaidNumber = orderNumber(prepaidOrderId, staffToken);

        String webhookBody = objectMapper.writeValueAsString(Map.of(
                "event", "payment.captured",
                "payload", Map.of("payment", Map.of("entity", Map.of(
                        "id", "pay_test_1",
                        "order_id", prepaidNumber,
                        "amount", 100000,
                        "status", "captured")))));
        String signature = hmacSha256Hex("test-razorpay-webhook-secret", webhookBody);

        // invalid signature -> 400
        mockMvc.perform(post("/api/webhooks/razorpay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Razorpay-Signature", "deadbeef")
                        .content(webhookBody))
                .andExpect(status().isBadRequest());

        // wrong amount -> 400
        String wrongBody = objectMapper.writeValueAsString(Map.of(
                "event", "payment.captured",
                "payload", Map.of("payment", Map.of("entity", Map.of(
                        "id", "pay_test_2",
                        "order_id", prepaidNumber,
                        "amount", 99999,
                        "status", "captured")))));
        String wrongSig = hmacSha256Hex("test-razorpay-webhook-secret", wrongBody);
        mockMvc.perform(post("/api/webhooks/razorpay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Razorpay-Signature", wrongSig)
                        .content(wrongBody))
                .andExpect(status().isBadRequest());

        // valid -> 200
        mockMvc.perform(post("/api/webhooks/razorpay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Razorpay-Signature", signature)
                        .content(webhookBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"));

        mockMvc.perform(get("/api/orders/" + prepaidOrderId)
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("PAID"));

        // already processed -> 200 already_processed
        mockMvc.perform(post("/api/webhooks/razorpay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Razorpay-Signature", signature)
                        .content(webhookBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("already_processed"));

        // cancel order restores stock
        long cancelOrderId = createOrder(staffToken, customerId, productId, 2, "COD");
        int stockBeforeCancel = objectMapper.readTree(
                mockMvc.perform(get("/api/products/" + productId)
                                .header("Authorization", "Bearer " + staffToken))
                        .andReturn().getResponse().getContentAsString()).get("stock").asInt();
        mockMvc.perform(patch("/api/orders/" + cancelOrderId + "/status")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "CANCELLED"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.paymentStatus").value("PENDING"));

        mockMvc.perform(get("/api/products/" + productId)
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stock").value(stockBeforeCancel + 2));

        // invalid transition: deliver a PLACED order -> 400
        long placedOrderId = createOrder(staffToken, customerId, productId, 1, "COD");
        mockMvc.perform(patch("/api/orders/" + placedOrderId + "/status")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "DELIVERED"))))
                .andExpect(status().isBadRequest());

        // return on non-delivered -> 400
        mockMvc.perform(post("/api/returns")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "orderId", placedOrderId,
                                "reason", "Not delivered yet"))))
                .andExpect(status().isBadRequest());

        // return flow on delivered COD order (orderId)
        long returnId = -1;
        MvcResult returnResult = mockMvc.perform(post("/api/returns")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "orderId", orderId,
                                "reason", "Item damaged"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("REQUESTED"))
                .andReturn();
        returnId = objectMapper.readTree(returnResult.getResponse().getContentAsString()).get("id").asLong();

        // duplicate return -> 409
        mockMvc.perform(post("/api/returns")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "orderId", orderId,
                                "reason", "Duplicate"))))
                .andExpect(status().isConflict());

        // support cannot update return status -> 403
        mockMvc.perform(patch("/api/returns/" + returnId + "/status")
                        .header("Authorization", "Bearer " + supportToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "APPROVED"))))
                .andExpect(status().isForbidden());

        // approve -> received -> refunded
        mockMvc.perform(patch("/api/returns/" + returnId + "/status")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "APPROVED"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        mockMvc.perform(patch("/api/returns/" + returnId + "/status")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "RECEIVED"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECEIVED"));

        int stockBeforeRefund = objectMapper.readTree(
                mockMvc.perform(get("/api/products/" + productId)
                                .header("Authorization", "Bearer " + staffToken))
                        .andReturn().getResponse().getContentAsString()).get("stock").asInt();

        mockMvc.perform(patch("/api/returns/" + returnId + "/status")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "REFUNDED"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUNDED"));

        // stock restored by 3
        mockMvc.perform(get("/api/products/" + productId)
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stock").value(stockBeforeRefund + 3));

        mockMvc.perform(get("/api/orders/" + orderId)
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RETURNED"))
                .andExpect(jsonPath("$.paymentStatus").value("REFUNDED"));

        // role restriction: support cannot create order
        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + supportToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", customerId,
                                "paymentMethod", "COD",
                                "items", new Object[]{Map.of("productId", productId, "quantity", 1)}))))
                .andExpect(status().isForbidden());

        // stock adjust
        int baseStock = objectMapper.readTree(
                mockMvc.perform(get("/api/products/" + productId)
                                .header("Authorization", "Bearer " + staffToken))
                        .andReturn().getResponse().getContentAsString()).get("stock").asInt();
        mockMvc.perform(patch("/api/products/" + productId + "/stock")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("delta", 5, "reason", "Restock"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stock").value(baseStock + 5));

        mockMvc.perform(patch("/api/products/" + productId + "/stock")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("delta", -100000))))
                .andExpect(status().isBadRequest());
    }
}
