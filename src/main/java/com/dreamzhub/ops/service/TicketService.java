package com.dreamzhub.ops.service;

import com.dreamzhub.ops.dto.PageResponse;
import com.dreamzhub.ops.dto.TicketCreateRequest;
import com.dreamzhub.ops.dto.TicketMessageRequest;
import com.dreamzhub.ops.dto.TicketMessageResponse;
import com.dreamzhub.ops.dto.TicketResponse;
import com.dreamzhub.ops.dto.TicketSummaryResponse;
import com.dreamzhub.ops.dto.TicketUpdateRequest;
import com.dreamzhub.ops.exception.BadRequestException;
import com.dreamzhub.ops.exception.NotFoundException;
import com.dreamzhub.ops.model.Customer;
import com.dreamzhub.ops.model.Order;
import com.dreamzhub.ops.model.SupportTicket;
import com.dreamzhub.ops.model.TicketMessage;
import com.dreamzhub.ops.model.TicketPriority;
import com.dreamzhub.ops.model.TicketStatus;
import com.dreamzhub.ops.model.User;
import com.dreamzhub.ops.repository.SupportTicketRepository;
import com.dreamzhub.ops.repository.UserRepository;
import com.dreamzhub.ops.security.CurrentUserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

@Service
public class TicketService {

    private final SupportTicketRepository ticketRepository;
    private final UserRepository userRepository;
    private final CustomerService customerService;
    private final OrderService orderService;
    private final CurrentUserService currentUserService;
    private final AuditService auditService;
    private final NotificationService notificationService;

    public TicketService(SupportTicketRepository ticketRepository,
                         UserRepository userRepository,
                         CustomerService customerService,
                         OrderService orderService,
                         CurrentUserService currentUserService,
                         AuditService auditService,
                         NotificationService notificationService) {
        this.ticketRepository = ticketRepository;
        this.userRepository = userRepository;
        this.customerService = customerService;
        this.orderService = orderService;
        this.currentUserService = currentUserService;
        this.auditService = auditService;
        this.notificationService = notificationService;
    }

    @Transactional
    public TicketResponse create(TicketCreateRequest request) {
        Customer customer = customerService.requireCustomer(request.customerId());
        Order order = null;
        if (request.orderId() != null) {
            order = orderService.requireOrder(request.orderId());
            if (!order.getCustomer().getId().equals(customer.getId())) {
                throw new BadRequestException("Order does not belong to this customer");
            }
        }
        SupportTicket ticket = new SupportTicket(
                generateTicketNumber(),
                customer,
                order,
                request.subject().trim(),
                request.description().trim(),
                request.priority() == null ? TicketPriority.MEDIUM : request.priority());
        SupportTicket saved = ticketRepository.save(ticket);
        auditService.record("TICKET_CREATED", "TICKET", saved.getId(),
                saved.getTicketNumber() + " - " + saved.getSubject());
        notificationService.sendToCustomer(customer,
                "Support ticket " + saved.getTicketNumber() + " is created. Our team will reply soon.");
        return TicketResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<TicketSummaryResponse> list(TicketStatus status, TicketPriority priority,
                                                    String q, int page, int size) {
        String query = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        List<TicketSummaryResponse> all = ticketRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(ticket -> status == null || ticket.getStatus() == status)
                .filter(ticket -> priority == null || ticket.getPriority() == priority)
                .filter(ticket -> query.isEmpty()
                        || ticket.getTicketNumber().toLowerCase(Locale.ROOT).contains(query)
                        || ticket.getSubject().toLowerCase(Locale.ROOT).contains(query)
                        || ticket.getCustomer().getName().toLowerCase(Locale.ROOT).contains(query)
                        || ticket.getCustomer().getPhone().toLowerCase(Locale.ROOT).contains(query))
                .map(TicketSummaryResponse::from)
                .toList();
        return PageResponse.of(all, page, size);
    }

    @Transactional(readOnly = true)
    public TicketResponse get(Long id) {
        return TicketResponse.from(requireTicket(id));
    }

    @Transactional
    public TicketResponse update(Long id, TicketUpdateRequest request) {
        SupportTicket ticket = requireTicket(id);
        if (request.status() != null && request.status() != ticket.getStatus()) {
            if (ticket.getStatus() == TicketStatus.CLOSED) {
                throw new BadRequestException("Closed tickets cannot be reopened");
            }
            TicketStatus target = request.status();
            ticket.setStatus(target);
            if (target == TicketStatus.RESOLVED || target == TicketStatus.CLOSED) {
                ticket.setResolvedAt(LocalDateTime.now());
            }
            if (target == TicketStatus.IN_PROGRESS && ticket.getAssignedTo() == null) {
                ticket.setAssignedTo(currentUserService.requireCurrentUser());
            }
        }
        if (request.priority() != null) {
            ticket.setPriority(request.priority());
        }
        if (request.assignedToId() != null) {
            User assignee = userRepository.findById(request.assignedToId())
                    .orElseThrow(() -> new NotFoundException("User not found: " + request.assignedToId()));
            ticket.setAssignedTo(assignee);
        }
        ticket.touch();
        SupportTicket saved = ticketRepository.save(ticket);
        auditService.record("TICKET_UPDATED", "TICKET", saved.getId(),
                saved.getTicketNumber() + ": status " + saved.getStatus() + ", priority " + saved.getPriority()
                        + (saved.getAssignedTo() == null ? "" : ", assigned to " + saved.getAssignedTo().getName()));
        return TicketResponse.from(saved);
    }

    @Transactional
    public TicketResponse addMessage(Long id, TicketMessageRequest request) {
        SupportTicket ticket = requireTicket(id);
        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw new BadRequestException("Cannot reply to a closed ticket");
        }
        User author = currentUserService.requireCurrentUser();
        TicketMessage message = new TicketMessage(author, request.message().trim());
        ticket.addMessage(message);
        if (ticket.getStatus() == TicketStatus.OPEN) {
            ticket.setStatus(TicketStatus.IN_PROGRESS);
        }
        if (ticket.getAssignedTo() == null) {
            ticket.setAssignedTo(author);
        }
        ticket.touch();
        SupportTicket saved = ticketRepository.save(ticket);
        auditService.record("TICKET_REPLIED", "TICKET", saved.getId(), saved.getTicketNumber());
        notificationService.sendToCustomer(saved.getCustomer(),
                "Support team replied on ticket " + saved.getTicketNumber() + ": " + request.message().trim());
        TicketResponse response = TicketResponse.from(saved);
        // Return the fresh list so the new message is included in order.
        TicketMessageResponse.from(message);
        return TicketResponse.from(requireTicket(saved.getId()));
    }

    private SupportTicket requireTicket(Long id) {
        return ticketRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Support ticket not found: " + id));
    }

    private String generateTicketNumber() {
        return "TKT-" + Long.toString(System.currentTimeMillis(), 36).toUpperCase(Locale.ROOT)
                + "-" + Integer.toHexString((int) (Math.random() * 0xFFFF)).toUpperCase(Locale.ROOT);
    }
}
