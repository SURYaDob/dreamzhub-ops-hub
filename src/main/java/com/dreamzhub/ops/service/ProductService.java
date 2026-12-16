package com.dreamzhub.ops.service;

import com.dreamzhub.ops.dto.PageResponse;
import com.dreamzhub.ops.dto.ProductRequest;
import com.dreamzhub.ops.dto.ProductResponse;
import com.dreamzhub.ops.dto.StockAdjustRequest;
import com.dreamzhub.ops.exception.BadRequestException;
import com.dreamzhub.ops.exception.ConflictException;
import com.dreamzhub.ops.exception.NotFoundException;
import com.dreamzhub.ops.model.Product;
import com.dreamzhub.ops.repository.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final AuditService auditService;

    public ProductService(ProductRepository productRepository, AuditService auditService) {
        this.productRepository = productRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> list(String q, String category, Boolean lowStock, int page, int size) {
        String query = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        String categoryFilter = category == null ? "" : category.trim().toLowerCase(Locale.ROOT);
        List<ProductResponse> all = productRepository.findAllByOrderByNameAsc().stream()
                .filter(product -> query.isEmpty()
                        || product.getName().toLowerCase(Locale.ROOT).contains(query)
                        || product.getSku().toLowerCase(Locale.ROOT).contains(query))
                .filter(product -> categoryFilter.isEmpty()
                        || product.getCategory().equalsIgnoreCase(categoryFilter))
                .filter(product -> lowStock == null || product.isLowStock() == lowStock)
                .map(ProductResponse::from)
                .toList();
        return PageResponse.of(all, page, size);
    }

    @Transactional(readOnly = true)
    public ProductResponse get(Long id) {
        return ProductResponse.from(requireProduct(id));
    }

    @Transactional
    public ProductResponse create(ProductRequest request) {
        String sku = request.sku().trim().toUpperCase(Locale.ROOT);
        if (productRepository.existsBySkuIgnoreCase(sku)) {
            throw new ConflictException("SKU already exists: " + sku);
        }
        Product product = new Product(
                sku,
                request.name().trim(),
                request.category().trim(),
                money(request.price()),
                request.stock(),
                request.lowStockThreshold());
        product.setActive(request.active() == null || request.active());
        Product saved = productRepository.save(product);
        auditService.record("PRODUCT_CREATED", "PRODUCT", saved.getId(),
                saved.getSku() + " - " + saved.getName() + ", stock " + saved.getStock());
        return ProductResponse.from(saved);
    }

    @Transactional
    public ProductResponse update(Long id, ProductRequest request) {
        Product product = requireProduct(id);
        String sku = request.sku().trim().toUpperCase(Locale.ROOT);
        productRepository.findBySkuIgnoreCase(sku)
                .filter(existing -> !existing.getId().equals(product.getId()))
                .ifPresent(existing -> {
                    throw new ConflictException("SKU already exists: " + sku);
                });
        product.setSku(sku);
        product.setName(request.name().trim());
        product.setCategory(request.category().trim());
        product.setPrice(money(request.price()));
        product.setStock(request.stock());
        product.setLowStockThreshold(request.lowStockThreshold());
        if (request.active() != null) {
            product.setActive(request.active());
        }
        product.setUpdatedAt(LocalDateTime.now());
        Product saved = productRepository.save(product);
        auditService.record("PRODUCT_UPDATED", "PRODUCT", saved.getId(),
                saved.getSku() + " - " + saved.getName() + ", price " + saved.getPrice());
        return ProductResponse.from(saved);
    }

    @Transactional
    public ProductResponse adjustStock(Long id, StockAdjustRequest request) {
        Product product = requireProduct(id);
        int newStock = product.getStock() + request.delta();
        if (newStock < 0) {
            throw new BadRequestException("Stock cannot be negative. Current stock is " + product.getStock());
        }
        int previous = product.getStock();
        product.setStock(newStock);
        product.setUpdatedAt(LocalDateTime.now());
        Product saved = productRepository.save(product);
        String reason = request.reason() == null || request.reason().isBlank() ? "" : " (" + request.reason().trim() + ")";
        auditService.record("STOCK_ADJUSTED", "PRODUCT", saved.getId(),
                saved.getSku() + ": " + previous + " -> " + newStock + ", delta " + request.delta() + reason);
        return ProductResponse.from(saved);
    }

    @Transactional
    public void deactivate(Long id) {
        Product product = requireProduct(id);
        if (product.isActive()) {
            product.setActive(false);
            product.setUpdatedAt(LocalDateTime.now());
            productRepository.save(product);
            auditService.record("PRODUCT_DEACTIVATED", "PRODUCT", product.getId(),
                    product.getSku() + " - " + product.getName());
        }
    }

    public Product requireProduct(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Product not found: " + id));
    }

    private BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
