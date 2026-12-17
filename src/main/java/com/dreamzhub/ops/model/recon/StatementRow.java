package com.dreamzhub.ops.model.recon;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "statement_rows", uniqueConstraints = @UniqueConstraint(columnNames = "transactionKey"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class StatementRow {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "batch_id", nullable = false)
    private ImportBatch batch;
    @Column(nullable = false, length = 120)
    private String reference;
    @Column(name = "transaction_date", nullable = false)
    private LocalDate transactionDate;
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;
    @Column(precision = 12, scale = 2)
    private BigDecimal fee;
    @Column(precision = 12, scale = 2)
    private BigDecimal net;
    @Column(name = "statement_id", length = 120)
    private String statementId;
    @Column(name = "transaction_key", nullable = false, length = 255)
    private String transactionKey;
    @Builder.Default
    @Column(name = "row_status", nullable = false, length = 30)
    private String rowStatus = "IMPORTED"; // IMPORTED, DUPLICATE
    @Column(name = "duplicate_of_id")
    private Long duplicateOfId;
    @Builder.Default
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
