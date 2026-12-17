package com.dreamzhub.ops.repository.recon;

import com.dreamzhub.ops.model.recon.StatementRow;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface StatementRowRepository extends JpaRepository<StatementRow, Long> {
    Optional<StatementRow> findByTransactionKey(String key);
    java.util.List<StatementRow> findByBatch_Id(Long batchId);
}
