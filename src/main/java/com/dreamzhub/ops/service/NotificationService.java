package com.dreamzhub.ops.service;

import com.dreamzhub.ops.model.Customer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Customer notifications (order updates, refunds, ticket replies).
 * Messages are written to the application log in this version.
 * Connect an SMS/WhatsApp provider (for example WhatsApp Cloud API) in production.
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    public void sendToCustomer(Customer customer, String message) {
        if (customer == null) {
            return;
        }
        log.info("[whatsapp:{}] {} - {}", customer.getPhone(), customer.getName(), message);
    }
}
