package com.dreamzhub.ops.service;

import com.dreamzhub.ops.dto.DashboardResponse;
import com.dreamzhub.ops.dto.ProductResponse;
import com.dreamzhub.ops.model.Order;
import com.dreamzhub.ops.model.OrderItem;
import com.dreamzhub.ops.model.OrderStatus;
import com.dreamzhub.ops.model.PaymentMethod;
import com.dreamzhub.ops.model.PaymentStatus;
import com.dreamzhub.ops.model.Product;
import com.dreamzhub.ops.model.ReturnRequest;
import com.dreamzhub.ops.model.ReturnStatus;
import com.dreamzhub.ops.model.SupportTicket;
import com.dreamzhub.ops.model.TicketStatus;
import com.dreamzhub.ops.repository.OrderRepository;
import com.dreamzhub.ops.repository.ProductRepository;
import com.dreamzhub.ops.repository.ReturnRequestRepository;
import com.dreamzhub.ops.repository.SupportTicketRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class DashboardService {

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final ReturnRequestRepository returnRequestRepository;
    private final SupportTicketRepository ticketRepository;

    public DashboardService(OrderRepository orderRepository,
                            ProductRepository productRepository,
                            ReturnRequestRepository returnRequestRepository,
                            SupportTicketRepository ticketRepository) {
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.returnRequestRepository = returnRequestRepository;
        this.ticketRepository = ticketRepository;
    }

    @Transactional(readOnly = true)
    public DashboardResponse summary() {
        List<Order> orders = orderRepository.findAllByOrderByCreatedAtDesc();
        List<Product> products = productRepository.findAllByOrderByNameAsc();
        List<ReturnRequest> returns = returnRequestRepository.findAllByOrderByCreatedAtDesc();
        List<SupportTicket> tickets = ticketRepository.findAllByOrderByCreatedAtDesc();

        LocalDate today = LocalDate.now();

        BigDecimal totalRevenue = BigDecimal.ZERO;
        BigDecimal pendingCodAmount = BigDecimal.ZERO;
        long pendingCodOrders = 0;
        long todayOrders = 0;
        Map<String, Long> statusCounts = new LinkedHashMap<>();
        for (OrderStatus status : OrderStatus.values()) {
            statusCounts.put(status.name(), 0L);
        }

        Map<LocalDate, BigDecimal> revenueByDay = new LinkedHashMap<>();
        Map<LocalDate, Long> ordersByDay = new LinkedHashMap<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            revenueByDay.put(day, BigDecimal.ZERO);
            ordersByDay.put(day, 0L);
        }

        for (Order order : orders) {
            statusCounts.merge(order.getStatus().name(), 1L, Long::sum);
            LocalDate orderDate = order.getCreatedAt().toLocalDate();
            if (orderDate.equals(today)) {
                todayOrders++;
            }
            if (ordersByDay.containsKey(orderDate)) {
                ordersByDay.merge(orderDate, 1L, Long::sum);
            }
            boolean paid = order.getPaymentStatus() == PaymentStatus.PAID;
            if (paid) {
                totalRevenue = totalRevenue.add(order.getTotalAmount());
                if (revenueByDay.containsKey(orderDate)) {
                    revenueByDay.merge(orderDate, order.getTotalAmount(), BigDecimal::add);
                }
            }
            boolean codOpen = order.getPaymentMethod() == PaymentMethod.COD
                    && order.getPaymentStatus() == PaymentStatus.PENDING
                    && order.getStatus() != OrderStatus.CANCELLED;
            if (codOpen) {
                pendingCodOrders++;
                pendingCodAmount = pendingCodAmount.add(order.getCodAmount());
            }
        }

        List<DashboardResponse.DailyStat> last7Days = new ArrayList<>();
        for (LocalDate day : revenueByDay.keySet()) {
            last7Days.add(new DashboardResponse.DailyStat(
                    day.toString(),
                    revenueByDay.get(day).setScale(2, RoundingMode.HALF_UP),
                    ordersByDay.get(day)));
        }

        List<ProductResponse> lowStockProducts = products.stream()
                .filter(Product::isLowStock)
                .sorted(Comparator.comparingInt(Product::getStock).thenComparing(Product::getName))
                .map(ProductResponse::from)
                .toList();

        long openTickets = tickets.stream()
                .filter(ticket -> ticket.getStatus() == TicketStatus.OPEN || ticket.getStatus() == TicketStatus.IN_PROGRESS)
                .count();
        long pendingReturns = returns.stream()
                .filter(item -> item.getStatus() == ReturnStatus.REQUESTED
                        || item.getStatus() == ReturnStatus.APPROVED
                        || item.getStatus() == ReturnStatus.RECEIVED)
                .count();
        long refundedReturns = returns.stream()
                .filter(item -> item.getStatus() == ReturnStatus.REFUNDED)
                .count();
        long deliveredOrReturned = orders.stream()
                .filter(order -> order.getStatus() == OrderStatus.DELIVERED || order.getStatus() == OrderStatus.RETURNED)
                .count();
        double returnRate = deliveredOrReturned == 0 ? 0.0
                : Math.round((refundedReturns * 1000.0) / deliveredOrReturned) / 10.0;

        Map<String, long[]> soldBySku = new LinkedHashMap<>();
        Map<String, String> namesBySku = new LinkedHashMap<>();
        Map<String, BigDecimal> revenueBySku = new LinkedHashMap<>();
        for (Order order : orders) {
            if (order.getStatus() == OrderStatus.CANCELLED) {
                continue;
            }
            for (OrderItem item : order.getItems()) {
                soldBySku.computeIfAbsent(item.getSku(), key -> new long[1])[0] += item.getQuantity();
                namesBySku.putIfAbsent(item.getSku(), item.getProductName());
                revenueBySku.merge(item.getSku(), item.getLineTotal(), BigDecimal::add);
            }
        }
        List<DashboardResponse.TopProduct> topProducts = soldBySku.keySet().stream()
                .map(sku -> new DashboardResponse.TopProduct(
                        namesBySku.get(sku),
                        sku,
                        soldBySku.get(sku)[0],
                        revenueBySku.get(sku).setScale(2, RoundingMode.HALF_UP)))
                .sorted(Comparator.comparing(DashboardResponse.TopProduct::revenue).reversed())
                .limit(5)
                .toList();

        return new DashboardResponse(
                orders.size(),
                todayOrders,
                totalRevenue.setScale(2, RoundingMode.HALF_UP),
                pendingCodAmount.setScale(2, RoundingMode.HALF_UP),
                pendingCodOrders,
                lowStockProducts.size(),
                openTickets,
                pendingReturns,
                returnRate,
                statusCounts,
                last7Days,
                topProducts,
                lowStockProducts);
    }
}
