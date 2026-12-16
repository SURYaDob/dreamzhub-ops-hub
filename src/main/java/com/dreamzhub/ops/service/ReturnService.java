package com.dreamzhub.ops.service;

import com.dreamzhub.ops.dto.PageResponse;
import com.dreamzhub.ops.dto.ReturnCreateRequest;
import com.dreamzhub.ops.dto.ReturnResponse;
import com.dreamzhub.ops.dto.ReturnStatusUpdateRequest;
import com.dreamzhub.ops.exception.BadRequestException;
import com.dreamzhub.ops.exception.ConflictException;
import com.dreamzhub.ops.exception.NotFoundException;
import com.dreamzhub.ops.model.Order;
import com.dreamzhub.ops.model.OrderStatus;
import com.dreamzhub.ops.model.PaymentStatus;
import com.dreamzhub.ops.model.ReturnRequest;
import com.dreamzhub.ops.model.ReturnStatus;
import com.dreamzhub.ops.repository.OrderRepository;
import com.dreamzhub.ops.repository.ReturnRequestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class ReturnService {

    private static final List<ReturnStatus> ACTIVE_STATUSES = List.of(
            ReturnStatus.REQUESTED, ReturnStatus.APPROVED, ReturnStatus.RECEIVED, ReturnStatus.REFUNDED);

    private final ReturnRequestRepository returnRequestRepository;
    private final OrderRepository orderRepository;
    private final OrderService orderService;
    private final AuditService auditService;
    private final NotificationService notificationService;

    public ReturnService(ReturnRequestRepository returnRequestRepository,
                         OrderRepository orderRepository,
                         OrderService orderService,
                         AuditService auditService,
                         NotificationService notificationService) {
        this.returnRequestRepository = returnRequestRepository;
        this.orderRepository = orderRepository;
        this.orderService = orderService;
        this.auditService = auditService;
        this.notificationService = notificationService;
    }

    @Transactional
    public ReturnResponse create(ReturnCreateRequest request) {
        Order order = orderService.requireOrder(request.orderId());
        if (order.getStatus() != OrderStatus.DELIVERED) {
            throw new BadRequestException("Only delivered orders can be returned");
        }
        if (returnRequestRepository.existsByOrderIdAndStatusIn(order.getId(), ACTIVE_STATUSES)) {
            throw new ConflictException("A return request already exists for this order");
        }
        ReturnRequest returnRequest = new ReturnRequest(
                generateReturnNumber(), order, request.reason().trim(), order.getTotalAmount());
        ReturnRequest saved = returnRequestRepository.save(returnRequest);
        auditService.record("RETURN_REQUESTED", "RETURN", saved.getId(),
                saved.getReturnNumber() + " for order " + order.getOrderNumber() + ", refund " + saved.getRefundAmount());
        notificationService.sendToCustomer(order.getCustomer(),
                "Return request " + saved.getReturnNumber() + " is received for order " + order.getOrderNumber() + ".");
        return ReturnResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<ReturnResponse> list(ReturnStatus status, int page, int size) {
        List<ReturnResponse> all = returnRequestRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(item -> status == null || item.getStatus() == status)
                .map(ReturnResponse::from)
                .toList();
        return PageResponse.of(all, page, size);
    }

    @Transactional(readOnly = true)
    public ReturnResponse get(Long id) {
        return ReturnResponse.from(requireReturn(id));
    }

    @Transactional
    public ReturnResponse updateStatus(Long id, ReturnStatusUpdateRequest request) {
        ReturnRequest returnRequest = requireReturn(id);
        ReturnStatus current = returnRequest.getStatus();
        ReturnStatus target = request.status();
        if (current == target) {
            throw new BadRequestException("Return request is already " + target);
        }
        boolean allowed = switch (current) {
            case REQUESTED -> target == ReturnStatus.APPROVED || target == ReturnStatus.REJECTED;
            case APPROVED -> target == ReturnStatus.RECEIVED;
            case RECEIVED -> target == ReturnStatus.REFUNDED;
            default -> false;
        };
        if (!allowed) {
            throw new BadRequestException("Cannot change return status from " + current + " to " + target);
        }

        LocalDateTime now = LocalDateTime.now();
        if (request.note() != null && !request.note().isBlank()) {
            returnRequest.setNote(request.note().trim());
        }
        returnRequest.setStatus(target);
        returnRequest.touch();

        Order order = returnRequest.getOrder();
        if (target == ReturnStatus.REFUNDED) {
            orderService.restockItems(order, now);
            order.setStatus(OrderStatus.RETURNED);
            if (order.getPaymentStatus() == PaymentStatus.PAID) {
                order.setPaymentStatus(PaymentStatus.REFUNDED);
            }
            order.setUpdatedAt(now);
            orderRepository.save(order);
            auditService.record("RETURN_REFUNDED", "RETURN", returnRequest.getId(),
                    returnRequest.getReturnNumber() + ", order " + order.getOrderNumber()
                            + ", refund " + returnRequest.getRefundAmount() + ", stock restored");
            notificationService.sendToCustomer(order.getCustomer(),
                    "Refund of Rs." + returnRequest.getRefundAmount() + " is done for order " + order.getOrderNumber() + ".");
        } else {
            auditService.record("RETURN_" + target.name(), "RETURN", returnRequest.getId(),
                    returnRequest.getReturnNumber() + " for order " + order.getOrderNumber());
            notificationService.sendToCustomer(order.getCustomer(),
                    "Return " + returnRequest.getReturnNumber() + " status is now " + target + ".");
        }

        ReturnRequest saved = returnRequestRepository.save(returnRequest);
        return ReturnResponse.from(saved);
    }

    private ReturnRequest requireReturn(Long id) {
        return returnRequestRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Return request not found: " + id));
    }

    private String generateReturnNumber() {
        String date = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        return "RET-" + date + "-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase(Locale.ROOT);
    }
}
