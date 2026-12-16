package com.dreamzhub.ops.service;

import com.dreamzhub.ops.dto.OrderCreateRequest;
import com.dreamzhub.ops.dto.OrderResponse;
import com.dreamzhub.ops.dto.OrderStatusUpdateRequest;
import com.dreamzhub.ops.dto.OrderSummaryResponse;
import com.dreamzhub.ops.dto.PageResponse;
import com.dreamzhub.ops.exception.BadRequestException;
import com.dreamzhub.ops.exception.NotFoundException;
import com.dreamzhub.ops.model.Customer;
import com.dreamzhub.ops.model.Order;
import com.dreamzhub.ops.model.OrderItem;
import com.dreamzhub.ops.model.OrderStatus;
import com.dreamzhub.ops.model.PaymentMethod;
import com.dreamzhub.ops.model.PaymentStatus;
import com.dreamzhub.ops.model.Product;
import com.dreamzhub.ops.repository.OrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class OrderService {

    public static final BigDecimal FREE_SHIPPING_THRESHOLD = new BigDecimal("499.00");
    public static final BigDecimal SHIPPING_FEE = new BigDecimal("49.00");

    private final OrderRepository orderRepository;
    private final CustomerService customerService;
    private final ProductService productService;
    private final AuditService auditService;
    private final NotificationService notificationService;

    public OrderService(OrderRepository orderRepository,
                        CustomerService customerService,
                        ProductService productService,
                        AuditService auditService,
                        NotificationService notificationService) {
        this.orderRepository = orderRepository;
        this.customerService = customerService;
        this.productService = productService;
        this.auditService = auditService;
        this.notificationService = notificationService;
    }

    @Transactional
    public OrderResponse create(OrderCreateRequest request) {
        Customer customer = customerService.requireCustomer(request.customerId());

        // Merge repeated product lines so stock is checked against the total quantity.
        Map<Long, Integer> quantities = new LinkedHashMap<>();
        for (OrderCreateRequest.Item item : request.items()) {
            quantities.merge(item.productId(), item.quantity(), Integer::sum);
        }

        Order order = new Order();
        order.setOrderNumber(generateOrderNumber());
        order.setCustomer(customer);
        order.setPaymentMethod(request.paymentMethod());
        order.setPaymentStatus(PaymentStatus.PENDING);
        order.setStatus(OrderStatus.PLACED);
        order.setNotes(request.notes() == null || request.notes().isBlank() ? null : request.notes().trim());

        BigDecimal subtotal = BigDecimal.ZERO;
        LocalDateTime now = LocalDateTime.now();
        for (Map.Entry<Long, Integer> entry : quantities.entrySet()) {
            Product product = productService.requireProduct(entry.getKey());
            int quantity = entry.getValue();
            if (!product.isActive()) {
                throw new BadRequestException("Product is not active: " + product.getName());
            }
            if (product.getStock() < quantity) {
                throw new BadRequestException("Not enough stock for " + product.getName()
                        + " (available: " + product.getStock() + ", requested: " + quantity + ")");
            }
            product.setStock(product.getStock() - quantity);
            product.setUpdatedAt(now);
            OrderItem item = new OrderItem(product, quantity, money(product.getPrice()));
            order.addItem(item);
            subtotal = subtotal.add(item.getLineTotal());
        }

        BigDecimal shippingFee = subtotal.compareTo(FREE_SHIPPING_THRESHOLD) >= 0 ? BigDecimal.ZERO.setScale(2) : SHIPPING_FEE;
        BigDecimal total = subtotal.add(shippingFee);
        order.setSubtotal(money(subtotal));
        order.setShippingFee(money(shippingFee));
        order.setTotalAmount(money(total));
        order.setCodAmount(request.paymentMethod() == PaymentMethod.COD ? money(total) : BigDecimal.ZERO.setScale(2));
        order.setCreatedAt(now);
        order.setUpdatedAt(now);

        Order saved = orderRepository.save(order);
        auditService.record("ORDER_CREATED", "ORDER", saved.getId(),
                saved.getOrderNumber() + ", " + customer.getName() + ", " + saved.getPaymentMethod()
                        + ", total " + saved.getTotalAmount());
        notificationService.sendToCustomer(customer,
                "Order " + saved.getOrderNumber() + " is placed. Total: Rs." + saved.getTotalAmount());
        return OrderResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderSummaryResponse> list(OrderStatus status, PaymentStatus paymentStatus,
                                                   PaymentMethod paymentMethod, String q, int page, int size) {
        String query = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        List<OrderSummaryResponse> all = orderRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(order -> status == null || order.getStatus() == status)
                .filter(order -> paymentStatus == null || order.getPaymentStatus() == paymentStatus)
                .filter(order -> paymentMethod == null || order.getPaymentMethod() == paymentMethod)
                .filter(order -> query.isEmpty()
                        || order.getOrderNumber().toLowerCase(Locale.ROOT).contains(query)
                        || order.getCustomer().getName().toLowerCase(Locale.ROOT).contains(query)
                        || order.getCustomer().getPhone().toLowerCase(Locale.ROOT).contains(query))
                .map(OrderSummaryResponse::from)
                .toList();
        return PageResponse.of(all, page, size);
    }

    @Transactional(readOnly = true)
    public OrderResponse get(Long id) {
        return OrderResponse.from(requireOrder(id));
    }

    @Transactional
    public OrderResponse updateStatus(Long id, OrderStatusUpdateRequest request) {
        Order order = requireOrder(id);
        OrderStatus current = order.getStatus();
        OrderStatus target = request.status();
        if (current == target) {
            throw new BadRequestException("Order is already " + target);
        }
        LocalDateTime now = LocalDateTime.now();

        switch (target) {
            case PACKED -> {
                requireCurrent(order, OrderStatus.PLACED, target);
                order.setStatus(OrderStatus.PACKED);
                order.setPackedAt(now);
                auditService.record("ORDER_PACKED", "ORDER", order.getId(), order.getOrderNumber());
                notificationService.sendToCustomer(order.getCustomer(),
                        "Order " + order.getOrderNumber() + " is packed and ready for pickup.");
            }
            case SHIPPED -> {
                requireCurrent(order, OrderStatus.PACKED, target);
                String courier = trimToNull(request.courier());
                String tracking = trimToNull(request.trackingNumber());
                if (courier == null || tracking == null) {
                    throw new BadRequestException("Courier and tracking number are required to ship an order");
                }
                order.setCourier(courier);
                order.setTrackingNumber(tracking);
                order.setStatus(OrderStatus.SHIPPED);
                order.setShippedAt(now);
                auditService.record("ORDER_SHIPPED", "ORDER", order.getId(),
                        order.getOrderNumber() + ", " + courier + ", " + tracking);
                notificationService.sendToCustomer(order.getCustomer(),
                        "Order " + order.getOrderNumber() + " is shipped by " + courier
                                + ". Tracking ID: " + tracking);
            }
            case DELIVERED -> {
                requireCurrent(order, OrderStatus.SHIPPED, target);
                order.setStatus(OrderStatus.DELIVERED);
                order.setDeliveredAt(now);
                if (order.getPaymentMethod() == PaymentMethod.COD) {
                    order.setPaymentStatus(PaymentStatus.PAID);
                    auditService.record("COD_COLLECTED", "ORDER", order.getId(),
                            order.getOrderNumber() + ", COD Rs." + order.getCodAmount() + " collected");
                    notificationService.sendToCustomer(order.getCustomer(),
                            "Order " + order.getOrderNumber() + " is delivered. COD payment received. Thank you!");
                } else {
                    auditService.record("ORDER_DELIVERED", "ORDER", order.getId(), order.getOrderNumber());
                    notificationService.sendToCustomer(order.getCustomer(),
                            "Order " + order.getOrderNumber() + " is delivered. Thank you!");
                }
            }
            case CANCELLED -> {
                if (current != OrderStatus.PLACED && current != OrderStatus.PACKED) {
                    throw new BadRequestException("Cannot change order status from " + current + " to " + target);
                }
                restockItems(order, now);
                order.setStatus(OrderStatus.CANCELLED);
                order.setCancelledAt(now);
                if (order.getPaymentStatus() == PaymentStatus.PAID) {
                    order.setPaymentStatus(PaymentStatus.REFUNDED);
                }
                auditService.record("ORDER_CANCELLED", "ORDER", order.getId(),
                        order.getOrderNumber() + ", stock restored");
                notificationService.sendToCustomer(order.getCustomer(),
                        "Order " + order.getOrderNumber() + " is cancelled.");
            }
            default -> throw new BadRequestException("Cannot change order status from " + current + " to " + target);
        }

        order.setUpdatedAt(now);
        Order saved = orderRepository.save(order);
        return OrderResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public Order requireOrder(Long id) {
        return orderRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Order not found: " + id));
    }

    public void restockItems(Order order, LocalDateTime now) {
        for (OrderItem item : order.getItems()) {
            Product product = item.getProduct();
            product.setStock(product.getStock() + item.getQuantity());
            product.setUpdatedAt(now);
        }
    }

    private void requireCurrent(Order order, OrderStatus expected, OrderStatus target) {
        if (order.getStatus() != expected) {
            throw new BadRequestException("Cannot change order status from " + order.getStatus()
                    + " to " + target);
        }
    }

    private String generateOrderNumber() {
        String date = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        for (int attempt = 0; attempt < 5; attempt++) {
            String candidate = "DZH-" + date + "-"
                    + UUID.randomUUID().toString().substring(0, 4).toUpperCase(Locale.ROOT);
            if (!orderRepository.existsByOrderNumberIgnoreCase(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not generate an order number");
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
