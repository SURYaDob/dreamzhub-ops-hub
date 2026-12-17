package com.dreamzhub.ops.repository.recon;

import com.dreamzhub.ops.model.recon.ReconciliationRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ReconciliationRecordRepository extends JpaRepository<ReconciliationRecord, Long> {
    List<ReconciliationRecord> findByRecordType(String type);
    List<ReconciliationRecord> findByStatus(String status);
}
