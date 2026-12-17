package com.dreamzhub.ops.controller;

import com.dreamzhub.ops.model.User;
import com.dreamzhub.ops.model.recon.ImportBatch;
import com.dreamzhub.ops.model.recon.ReconciliationRecord;
import com.dreamzhub.ops.service.ReconciliationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/reconciliation")
public class ReconciliationController {
    private final ReconciliationService service;
    private final com.dreamzhub.ops.repository.recon.ImportBatchRepository batchRepository;
    private final com.dreamzhub.ops.repository.recon.ReconciliationRecordRepository recordRepository;
    private final com.dreamzhub.ops.repository.UserRepository userRepository;

    public ReconciliationController(ReconciliationService service,
                                    com.dreamzhub.ops.repository.recon.ImportBatchRepository batchRepository,
                                    com.dreamzhub.ops.repository.recon.ReconciliationRecordRepository recordRepository,
                                    com.dreamzhub.ops.repository.UserRepository userRepository) {
        this.service = service;
        this.batchRepository = batchRepository;
        this.recordRepository = recordRepository;
        this.userRepository = userRepository;
    }

    private User currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String email = auth.getName();
        return userRepository.findByEmailIgnoreCase(email).orElseThrow();
    }

    private boolean canWrite() {
        String r = currentUser().getRole().name();
        return r.equals("ADMIN") || r.equals("STAFF");
    }

    @PostMapping("/preview")
    public List<ReconciliationService.PreviewRow> preview(@RequestBody Map<String, String> body) {
        if (!canWrite()) throw new org.springframework.security.access.AccessDeniedException("Forbidden");
        return service.preview(body.get("type"), body.get("csv"));
    }

    @PostMapping("/import")
    public ImportBatch importCsv(@RequestBody Map<String, String> body) {
        if (!canWrite()) throw new org.springframework.security.access.AccessDeniedException("Forbidden");
        return service.commit(body.get("type"), body.get("fileName"), body.get("csv"), currentUser());
    }

    @GetMapping("/batches")
    public List<ImportBatch> batches() {
        return batchRepository.findAll();
    }

    @GetMapping("/records")
    public List<ReconciliationRecord> records(@RequestParam(required = false) String type,
                                             @RequestParam(required = false) String status) {
        if (type != null && !type.isBlank()) return recordRepository.findByRecordType(type);
        if (status != null && !status.isBlank()) return recordRepository.findByStatus(status);
        return recordRepository.findAll();
    }

    @PostMapping("/records/{id}/resolve")
    public ReconciliationRecord resolve(@PathVariable Long id, @RequestBody Map<String, String> body) {
        if (!canWrite()) throw new org.springframework.security.access.AccessDeniedException("Forbidden");
        ReconciliationRecord rec = recordRepository.findById(id).orElseThrow();
        rec.setStatus("RESOLVED");
        rec.setResolvedBy(currentUser());
        rec.setResolvedAt(java.time.LocalDateTime.now());
        rec.setResolutionReason(body.get("reason"));
        return recordRepository.save(rec);
    }

    @PostMapping("/records/{id}/reopen")
    public ReconciliationRecord reopen(@PathVariable Long id, @RequestBody Map<String, String> body) {
        if (!canWrite()) throw new org.springframework.security.access.AccessDeniedException("Forbidden");
        ReconciliationRecord rec = recordRepository.findById(id).orElseThrow();
        rec.setStatus("REOPENED");
        rec.setReopenedReason(body.get("reason"));
        return recordRepository.save(rec);
    }

    @GetMapping("/export")
    public ResponseEntity<String> export(@RequestParam(required = false) String type) {
        List<ReconciliationRecord> recs = (type != null && !type.isBlank()) ? recordRepository.findByRecordType(type) : recordRepository.findAll();
        StringBuilder sb = new StringBuilder("reference,expected,actual,variance,status\n");
        for (ReconciliationRecord r : recs) {
            sb.append(r.getReference()).append(",").append(r.getExpectedAmount()).append(",")
              .append(r.getActualAmount()).append(",").append(r.getVariance()).append(",").append(r.getStatus()).append("\n");
        }
        return ResponseEntity.ok().header("Content-Type", "text/csv").body(sb.toString());
    }
}
