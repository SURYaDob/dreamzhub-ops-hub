package com.dreamzhub.ops.repository.recon;

import com.dreamzhub.ops.model.recon.ImportBatch;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ImportBatchRepository extends JpaRepository<ImportBatch, Long> {
    Optional<ImportBatch> findByFileHash(String fileHash);
}
