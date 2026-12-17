package com.dreamzhub.ops.service;

import com.dreamzhub.ops.model.Order;
import com.dreamzhub.ops.model.OrderStatus;
import com.dreamzhub.ops.model.PaymentMethod;
import com.dreamzhub.ops.model.ReturnRequest;
import com.dreamzhub.ops.model.User;
import com.dreamzhub.ops.model.recon.ImportBatch;
import com.dreamzhub.ops.model.recon.ReconciliationRecord;
import com.dreamzhub.ops.model.recon.StatementRow;
import com.dreamzhub.ops.repository.OrderRepository;
import com.dreamzhub.ops.repository.ReturnRequestRepository;
import com.dreamzhub.ops.repository.recon.ImportBatchRepository;
import com.dreamzhub.ops.repository.recon.ReconciliationRecordRepository;
import com.dreamzhub.ops.repository.recon.StatementRowRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;

@Service
public class ReconciliationService {
    private final ImportBatchRepository batchRepository;
    private final StatementRowRepository rowRepository;
    private final ReconciliationRecordRepository recordRepository;
    private final OrderRepository orderRepository;
    private final ReturnRequestRepository returnRepository;

    public ReconciliationService(ImportBatchRepository batchRepository, StatementRowRepository rowRepository,
                                 ReconciliationRecordRepository recordRepository, OrderRepository orderRepository,
                                 ReturnRequestRepository returnRepository) {
        this.batchRepository = batchRepository;
        this.rowRepository = rowRepository;
        this.recordRepository = recordRepository;
        this.orderRepository = orderRepository;
        this.returnRepository = returnRepository;
    }

    public static class PreviewRow {
        public int rowNumber;
        public Map<String, String> values = new LinkedHashMap<>();
        public boolean valid;
        public List<String> errors = new ArrayList<>();
    }

    public List<PreviewRow> preview(String type, String csv) {
        List<PreviewRow> out = new ArrayList<>();
        String[] lines = csv.split("\\r?\\n");
        if (lines.length == 0) return out;
        String[] header = lines[0].split(",", -1);
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].trim().isEmpty()) continue;
            String[] cols = lines[i].split(",", -1);
            PreviewRow pr = new PreviewRow();
            pr.rowNumber = i;
            for (int j = 0; j < header.length && j < cols.length; j++) pr.values.put(header[j].trim(), cols[j].trim());
            validate(type, pr);
            out.add(pr);
        }
        return out;
    }

    private void validate(String type, PreviewRow pr) {
        try {
            require(pr, "reference");
            require(pr, "transactionDate");
            LocalDate.parse(pr.values.get("transactionDate"));
            if (type.equals("COD_REMITTANCE") || type.equals("REFUND_STATEMENT")) {
                parseBD(pr.values.get("amount"));
            } else if (type.equals("PAYMENT_SETTLEMENT")) {
                parseBD(pr.values.get("gross"));
                parseBD(pr.values.get("net"));
            }
            pr.valid = pr.errors.isEmpty();
        } catch (Exception e) {
            pr.errors.add(e.getMessage());
            pr.valid = false;
        }
    }

    private void require(PreviewRow pr, String key) {
        if (!pr.values.containsKey(key) || pr.values.get(key).isBlank()) pr.errors.add("Missing " + key);
    }

    private BigDecimal parseBD(String s) {
        if (s == null || s.isBlank()) throw new IllegalArgumentException("Missing amount");
        return new BigDecimal(s);
    }

    @Transactional
    public ImportBatch commit(String type, String fileName, String csv, User uploader) {
        String hash = sha256(csv);
        Optional<ImportBatch> existing = batchRepository.findByFileHash(hash);
        if (existing.isPresent()) return existing.get();

        List<PreviewRow> preview = preview(type, csv);
        ImportBatch batch = ImportBatch.builder().type(type).fileName(fileName).fileHash(hash).uploadedBy(uploader).build();
        batch = batchRepository.save(batch);

        int accepted = 0, rejected = 0, duplicates = 0;
        for (PreviewRow pr : preview) {
            if (!pr.valid) { rejected++; continue; }
            String key = transactionKey(type, pr);
            if (rowRepository.findByTransactionKey(key).isPresent()) { duplicates++; continue; }
            StatementRow row = StatementRow.builder()
                .batch(batch)
                .reference(pr.values.get("reference"))
                .transactionDate(LocalDate.parse(pr.values.get("transactionDate")))
                .amount(pr.values.containsKey("amount") ? new BigDecimal(pr.values.get("amount")) : new BigDecimal(pr.values.get("net")))
                .fee(pr.values.containsKey("fee") ? (pr.values.get("fee").isBlank() ? null : new BigDecimal(pr.values.get("fee"))) : null)
                .net(pr.values.containsKey("net") ? new BigDecimal(pr.values.get("net")) : null)
                .statementId(pr.values.getOrDefault("statementId", ""))
                .transactionKey(key)
                .build();
            try {
                rowRepository.saveAndFlush(row);
                accepted++;
            } catch (Exception e) {
                duplicates++;
            }
        }
        batch.setAcceptedCount(accepted);
        batch.setRejectedCount(rejected);
        batch.setDuplicateCount(duplicates);
        batchRepository.save(batch);

        reconcile(batch, type);
        return batch;
    }

    private String transactionKey(String type, PreviewRow pr) {
        String ref = pr.values.get("reference");
        String date = pr.values.get("transactionDate");
        String amt = pr.values.containsKey("amount") ? pr.values.get("amount") : pr.values.get("net");
        String provider = pr.values.getOrDefault("providerRefundId", "");
        return type + "|" + ref + "|" + date + "|" + amt + "|" + provider;
    }

    private void reconcile(ImportBatch batch, String type) {
        List<StatementRow> rows = rowRepository.findByBatch_Id(batch.getId());
        if (type.equals("COD_REMITTANCE")) {
            for (StatementRow row : rows) {
                Order order = findOrderByRef(row.getReference());
                if (order == null) {
                    saveRecord("COD", row.getReference(), BigDecimal.ZERO, row.getAmount(), row.getAmount(), "UNMATCHED_STATEMENT", batch);
                } else {
                    BigDecimal expected = order.getCodAmount().compareTo(BigDecimal.ZERO) > 0 ? order.getCodAmount() : order.getTotalAmount();
                    BigDecimal variance = row.getAmount().subtract(expected);
                    String status = variance.compareTo(BigDecimal.ZERO) == 0 ? "MATCHED" : "AMOUNT_MISMATCH";
                    saveRecord("COD", row.getReference(), expected, row.getAmount(), variance, status, batch);
                }
            }
            // missing settlements: delivered COD orders not matched
            for (Order o : orderRepository.findAll()) {
                if (o.getStatus() == OrderStatus.DELIVERED && o.getPaymentMethod() == PaymentMethod.COD) {
                    boolean matched = rows.stream().anyMatch(r -> r.getReference().equalsIgnoreCase(o.getOrderNumber()));
                    if (!matched) {
                        BigDecimal expected = o.getCodAmount().compareTo(BigDecimal.ZERO) > 0 ? o.getCodAmount() : o.getTotalAmount();
                        saveRecord("COD", o.getOrderNumber(), expected, BigDecimal.ZERO, expected.negate(), "MISSING_SETTLEMENT", batch);
                    }
                }
            }
        } else if (type.equals("PAYMENT_SETTLEMENT")) {
            for (StatementRow row : rows) {
                Order order = findOrderByRef(row.getReference());
                BigDecimal actual = row.getNet() != null ? row.getNet() : row.getAmount();
                if (order == null) {
                    saveRecord("PAYMENT", row.getReference(), BigDecimal.ZERO, actual, actual, "UNMATCHED_STATEMENT", batch);
                } else {
                    BigDecimal expected = order.getTotalAmount();
                    BigDecimal variance = actual.subtract(expected);
                    String status = variance.compareTo(BigDecimal.ZERO) == 0 ? "MATCHED" : "AMOUNT_MISMATCH";
                    saveRecord("PAYMENT", row.getReference(), expected, actual, variance, status, batch);
                }
            }
        } else if (type.equals("REFUND_STATEMENT")) {
            // cumulative refund tracking
            Map<String, BigDecimal> cumulative = new HashMap<>();
            for (StatementRow row : rows) {
                ReturnRequest rr = findReturnByRef(row.getReference());
                BigDecimal expected = rr != null ? rr.getRefundAmount() : BigDecimal.ZERO;
                BigDecimal cum = cumulative.getOrDefault(row.getReference(), BigDecimal.ZERO).add(row.getAmount());
                cumulative.put(row.getReference(), cum);
                String status;
                if (rr == null) status = "UNMATCHED_STATEMENT";
                else if (cum.compareTo(expected) > 0) status = "OVER_REFUND";
                else if (cum.compareTo(expected) == 0) status = "MATCHED";
                else status = "PARTIAL";
                saveRecord("REFUND", row.getReference(), expected, cum, expected.subtract(cum), status, batch);
            }
        }
    }

    private Order findOrderByRef(String ref) {
        return orderRepository.findByOrderNumberIgnoreCase(ref).orElse(null);
    }

    private ReturnRequest findReturnByRef(String ref) {
        for (ReturnRequest r : returnRepository.findAll()) {
            if (r.getReturnNumber().equalsIgnoreCase(ref)) return r;
            if (r.getOrder() != null && r.getOrder().getOrderNumber().equalsIgnoreCase(ref)) return r;
        }
        return null;
    }

    private void saveRecord(String type, String ref, BigDecimal expected, BigDecimal actual, BigDecimal variance, String status, ImportBatch batch) {
        ReconciliationRecord rec = ReconciliationRecord.builder()
            .recordType(type).reference(ref).expectedAmount(expected).actualAmount(actual)
            .variance(variance).status(status).sourceBatch(batch).build();
        recordRepository.save(rec);
    }

    private String sha256(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) { throw new RuntimeException(e); }
    }
}
