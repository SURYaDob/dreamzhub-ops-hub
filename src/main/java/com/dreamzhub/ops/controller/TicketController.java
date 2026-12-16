package com.dreamzhub.ops.controller;

import com.dreamzhub.ops.dto.PageResponse;
import com.dreamzhub.ops.dto.TicketCreateRequest;
import com.dreamzhub.ops.dto.TicketMessageRequest;
import com.dreamzhub.ops.dto.TicketResponse;
import com.dreamzhub.ops.dto.TicketSummaryResponse;
import com.dreamzhub.ops.dto.TicketUpdateRequest;
import com.dreamzhub.ops.model.TicketPriority;
import com.dreamzhub.ops.model.TicketStatus;
import com.dreamzhub.ops.service.TicketService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketService ticketService;

    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @GetMapping
    public PageResponse<TicketSummaryResponse> list(
            @RequestParam(required = false) TicketStatus status,
            @RequestParam(required = false) TicketPriority priority,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ticketService.list(status, priority, q, page, size);
    }

    @GetMapping("/{id}")
    public TicketResponse get(@PathVariable Long id) {
        return ticketService.get(id);
    }

    @PostMapping
    public ResponseEntity<TicketResponse> create(@Valid @RequestBody TicketCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ticketService.create(request));
    }

    @PatchMapping("/{id}")
    public TicketResponse update(@PathVariable Long id, @Valid @RequestBody TicketUpdateRequest request) {
        return ticketService.update(id, request);
    }

    @PostMapping("/{id}/messages")
    public TicketResponse addMessage(@PathVariable Long id, @Valid @RequestBody TicketMessageRequest request) {
        return ticketService.addMessage(id, request);
    }
}
