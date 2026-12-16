package com.dreamzhub.ops;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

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
class SupportFlowIntegrationTest {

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

    @Test
    void ticketFlow() throws Exception {
        String adminToken = login("admin@demo.com", "Password@123");
        String staffToken = login("staff@demo.com", "Password@123");
        String supportToken = login("support@demo.com", "Password@123");

        // create a customer for the ticket
        MvcResult customerResult = mockMvc.perform(post("/api/customers")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Ticket Customer",
                                "phone", "9000000000",
                                "email", "ticket-" + UUID.randomUUID() + "@example.com",
                                "city", "Nagpur",
                                "address", "Test"))))
                .andExpect(status().isCreated())
                .andReturn();
        long customerId = objectMapper.readTree(customerResult.getResponse().getContentAsString()).get("id").asLong();

        MvcResult createResult = mockMvc.perform(post("/api/tickets")
                        .header("Authorization", "Bearer " + supportToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "customerId", customerId,
                                "subject", "Test ticket " + UUID.randomUUID(),
                                "description", "Something went wrong",
                                "priority", "HIGH"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.priority").value("HIGH"))
                .andReturn();
        long ticketId = objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asLong();

        // reply -> IN_PROGRESS with one message
        mockMvc.perform(post("/api/tickets/" + ticketId + "/messages")
                        .header("Authorization", "Bearer " + supportToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("message", "We are looking into it"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.messages", org.hamcrest.Matchers.hasSize(1)))
                .andExpect(jsonPath("$.messages[0].body").value("We are looking into it"));

        // reply to closed not allowed: close first
        mockMvc.perform(patch("/api/tickets/" + ticketId)
                        .header("Authorization", "Bearer " + supportToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "CLOSED"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));

        mockMvc.perform(post("/api/tickets/" + ticketId + "/messages")
                        .header("Authorization", "Bearer " + supportToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("message", "Late reply"))))
                .andExpect(status().isBadRequest());

        // health public
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void dashboardAndAudit() throws Exception {
        String adminToken = login("admin@demo.com", "Password@123");
        String staffToken = login("staff@demo.com", "Password@123");

        mockMvc.perform(get("/api/dashboard/summary")
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalOrders").isNumber())
                .andExpect(jsonPath("$.totalRevenue").isNumber())
                .andExpect(jsonPath("$.revenueLast7Days", org.hamcrest.Matchers.hasSize(7)))
                .andExpect(jsonPath("$.orderStatusCounts.PLACED").isNumber())
                .andExpect(jsonPath("$.lowStockProducts").isArray())
                .andExpect(jsonPath("$.topProducts").isArray());

        // staff cannot read audit
        mockMvc.perform(get("/api/audit")
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isForbidden());

        // admin can
        mockMvc.perform(get("/api/audit")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());

        // product deactivate
        MvcResult productResult = mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sku", "DEACT-" + UUID.randomUUID(),
                                "name", "Deactivate Me",
                                "category", "Toys",
                                "price", 100,
                                "stock", 5,
                                "lowStockThreshold", 2))))
                .andExpect(status().isCreated())
                .andReturn();
        long productId = objectMapper.readTree(productResult.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/products/" + productId)
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/products/" + productId)
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }
}
