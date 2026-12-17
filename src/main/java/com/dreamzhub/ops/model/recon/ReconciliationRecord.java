package com.dreamzhub.ops.model.recon;

import com.dreamzhub.ops.model.User;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "reconciliation_records")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ReconciliationRecord {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "record_type", nullable = false, length = 40)
    private String recordType; // COD, PAYMENT, REFUND
    @Column(nullable = false, length = 120)
    private String reference;
    @Column(name = "expected_amount", precision = 12, scale = 2)
    private BigDecimal expectedAmount = BigDecimal.ZERO;
    @Column(name = "actual_amount", precision = 12, scale = 2)
    private BigDecimal actualAmount = BigDecimal.ZERO;
    @Column(precision = 12, scale = 2)
    private BigDecimal variance = BigDecimal.ZERO;
    @Column(nullable = false, length = 30)
    private String status; // MATCHED, PARTIAL, AMOUNT_MISMATCH, MISSING_SETTLEMENT, UNMATCHED_STATEMENT, OVER_REFUND
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_batch_id")
    private ImportBatch sourceBatch;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resolved_by")
    private User resolvedBy;
    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;
    @Column(name = "resolution_reason", length = 500)
    private String resolutionReason;
    @Column(name = "reopened_reason", length = 500)
    private String reopenedReason;
    @Builder.Default
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
