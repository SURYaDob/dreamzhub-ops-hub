package com.dreamzhub.ops.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record DashboardResponse(
        long totalOrders,
        long todayOrders,
        BigDecimal totalRevenue,
        BigDecimal pendingCodAmount,
        long pendingCodOrders,
        long lowStockCount,
        long openTickets,
        long pendingReturns,
        double returnRate,
        Map<String, Long> orderStatusCounts,
        List<DailyStat> revenueLast7Days,
        List<TopProduct> topProducts,
        List<ProductResponse> lowStockProducts) {

    public record DailyStat(String date, BigDecimal revenue, long orders) {
    }

    public record TopProduct(String productName, String sku, long quantitySold, BigDecimal revenue) {
    }
}
