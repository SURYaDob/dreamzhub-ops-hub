package com.dreamzhub.ops;

import com.dreamzhub.ops.model.Order;
import com.dreamzhub.ops.model.OrderStatus;
import com.dreamzhub.ops.model.PaymentMethod;
import com.dreamzhub.ops.repository.OrderRepository;
import com.dreamzhub.ops.repository.recon.ReconciliationRecordRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReconciliationIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired OrderRepository orderRepository;
    @Autowired ReconciliationRecordRepository recordRepository;

    private String login(String email) throws Exception {
        String res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"" + email + "\",\"password\":\"Password@123\"}"))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return om.readTree(res).get("token").asText();
    }

    @Test
    void codMatchAndDuplicate() throws Exception {
        String token = login("admin@demo.com");
        Order codOrder = orderRepository.findAll().stream()
            .filter(o -> o.getStatus() == OrderStatus.DELIVERED && o.getPaymentMethod() == PaymentMethod.COD)
            .findFirst().orElseThrow();
        String csv = "reference,transactionDate,amount,statementId\n" + codOrder.getOrderNumber() + ",2026-01-01," + codOrder.getCodAmount().toPlainString() + ",BATCH1\n";
        // preview
        mvc.perform(post("/api/reconciliation/preview").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
            .content("{\"type\":\"COD_REMITTANCE\",\"csv\":\"" + csv.replace("\n", "\\n") + "\"}"))
            .andExpect(status().isOk());
        // commit
        mvc.perform(post("/api/reconciliation/import").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
            .content("{\"type\":\"COD_REMITTANCE\",\"fileName\":\"cod.csv\",\"csv\":\"" + csv.replace("\n", "\\n") + "\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.acceptedCount").value(1));
        // duplicate row import (different file, same transaction key)
        String csv2 = "reference,transactionDate,amount,statementId\n" + codOrder.getOrderNumber() + ",2026-01-01," + codOrder.getCodAmount().toPlainString() + ",BATCH2\n";
        mvc.perform(post("/api/reconciliation/import").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
            .content("{\"type\":\"COD_REMITTANCE\",\"fileName\":\"cod2.csv\",\"csv\":\"" + csv2.replace("\n", "\\n") + "\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.duplicateCount").value(1));
        // record matched
        boolean matched = recordRepository.findAll().stream()
            .anyMatch(r -> r.getReference().equals(codOrder.getOrderNumber()) && r.getStatus().equals("MATCHED"));
        org.junit.jupiter.api.Assertions.assertTrue(matched);
    }

    @Test
    void shortRemittanceException() throws Exception {
        String token = login("admin@demo.com");
        Order codOrder = orderRepository.findAll().stream()
            .filter(o -> o.getStatus() == OrderStatus.DELIVERED && o.getPaymentMethod() == PaymentMethod.COD)
            .findFirst().orElseThrow();
        BigDecimal shortAmt = codOrder.getCodAmount().subtract(new BigDecimal("100.00"));
        String csv = "reference,transactionDate,amount,statementId\n" + codOrder.getOrderNumber() + ",2026-01-01," + shortAmt.toPlainString() + ",BATCH2\n";
        mvc.perform(post("/api/reconciliation/import").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
            .content("{\"type\":\"COD_REMITTANCE\",\"fileName\":\"short.csv\",\"csv\":\"" + csv.replace("\n", "\\n") + "\"}"))
            .andExpect(status().isOk());
        boolean mismatch = recordRepository.findAll().stream()
            .anyMatch(r -> r.getReference().equals(codOrder.getOrderNumber()) && r.getStatus().equals("AMOUNT_MISMATCH"));
        org.junit.jupiter.api.Assertions.assertTrue(mismatch);
    }

    @Test
    void supportReadOnly() throws Exception {
        String token = login("support@demo.com");
        mvc.perform(post("/api/reconciliation/import").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
            .content("{\"type\":\"COD_REMITTANCE\",\"fileName\":\"x.csv\",\"csv\":\"reference,transactionDate,amount\\na,2026-01-01,10\"}"))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/reconciliation/batches").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk());
    }
}
