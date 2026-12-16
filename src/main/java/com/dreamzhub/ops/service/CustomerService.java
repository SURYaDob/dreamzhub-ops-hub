package com.dreamzhub.ops.service;

import com.dreamzhub.ops.dto.CustomerRequest;
import com.dreamzhub.ops.dto.CustomerResponse;
import com.dreamzhub.ops.dto.PageResponse;
import com.dreamzhub.ops.exception.NotFoundException;
import com.dreamzhub.ops.model.Customer;
import com.dreamzhub.ops.repository.CustomerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final AuditService auditService;

    public CustomerService(CustomerRepository customerRepository, AuditService auditService) {
        this.customerRepository = customerRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public PageResponse<CustomerResponse> list(String q, int page, int size) {
        String query = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        List<CustomerResponse> all = customerRepository.findAllByOrderByNameAsc().stream()
                .filter(customer -> query.isEmpty()
                        || customer.getName().toLowerCase(Locale.ROOT).contains(query)
                        || customer.getPhone().toLowerCase(Locale.ROOT).contains(query)
                        || customer.getEmail().toLowerCase(Locale.ROOT).contains(query)
                        || customer.getCity().toLowerCase(Locale.ROOT).contains(query))
                .map(CustomerResponse::from)
                .toList();
        return PageResponse.of(all, page, size);
    }

    @Transactional(readOnly = true)
    public CustomerResponse get(Long id) {
        return CustomerResponse.from(requireCustomer(id));
    }

    @Transactional
    public CustomerResponse create(CustomerRequest request) {
        Customer customer = new Customer(
                request.name().trim(),
                request.phone().trim(),
                request.email().trim().toLowerCase(Locale.ROOT),
                request.city().trim(),
                request.address() == null ? null : request.address().trim());
        Customer saved = customerRepository.save(customer);
        auditService.record("CUSTOMER_CREATED", "CUSTOMER", saved.getId(),
                saved.getName() + ", " + saved.getCity());
        return CustomerResponse.from(saved);
    }

    @Transactional
    public CustomerResponse update(Long id, CustomerRequest request) {
        Customer customer = requireCustomer(id);
        customer.setName(request.name().trim());
        customer.setPhone(request.phone().trim());
        customer.setEmail(request.email().trim().toLowerCase(Locale.ROOT));
        customer.setCity(request.city().trim());
        customer.setAddress(request.address() == null ? null : request.address().trim());
        Customer saved = customerRepository.save(customer);
        auditService.record("CUSTOMER_UPDATED", "CUSTOMER", saved.getId(),
                saved.getName() + ", " + saved.getCity());
        return CustomerResponse.from(saved);
    }

    public Customer requireCustomer(Long id) {
        return customerRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Customer not found: " + id));
    }
}
