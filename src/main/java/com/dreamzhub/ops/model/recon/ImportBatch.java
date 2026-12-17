package com.dreamzhub.ops.model.recon;

import com.dreamzhub.ops.model.User;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "import_batches")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ImportBatch {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 40)
    private String type; // COD_REMITTANCE, PAYMENT_SETTLEMENT, REFUND_STATEMENT
    @Column(nullable = false, length = 255)
    private String fileName;
    @Column(nullable = false, length = 64)
    private String fileHash;
    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "uploaded_by")
    private User uploadedBy;
    @Builder.Default
    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
    @Column(nullable = false)
    private int acceptedCount = 0;
    @Column(nullable = false)
    private int rejectedCount = 0;
    @Column(nullable = false)
    private int duplicateCount = 0;
}
