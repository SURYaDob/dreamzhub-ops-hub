package com.dreamzhub.ops.controller;

import com.dreamzhub.ops.dto.PageResponse;
import com.dreamzhub.ops.dto.ReturnCreateRequest;
import com.dreamzhub.ops.dto.ReturnResponse;
import com.dreamzhub.ops.dto.ReturnStatusUpdateRequest;
import com.dreamzhub.ops.model.ReturnStatus;
import com.dreamzhub.ops.service.ReturnService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/returns")
public class ReturnController {

    private final ReturnService returnService;

    public ReturnController(ReturnService returnService) {
        this.returnService = returnService;
    }

    @GetMapping
    public PageResponse<ReturnResponse> list(
            @RequestParam(required = false) ReturnStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return returnService.list(status, page, size);
    }

    @GetMapping("/{id}")
    public ReturnResponse get(@PathVariable Long id) {
        return returnService.get(id);
    }

    @PostMapping
    public ResponseEntity<ReturnResponse> create(@Valid @RequestBody ReturnCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(returnService.create(request));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN','STAFF')")
    public ReturnResponse updateStatus(@PathVariable Long id, @Valid @RequestBody ReturnStatusUpdateRequest request) {
        return returnService.updateStatus(id, request);
    }
}
