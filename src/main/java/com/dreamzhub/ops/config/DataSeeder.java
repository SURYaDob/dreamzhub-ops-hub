package com.dreamzhub.ops.config;

import com.dreamzhub.ops.model.Customer;
import com.dreamzhub.ops.model.Order;
import com.dreamzhub.ops.model.OrderItem;
import com.dreamzhub.ops.model.OrderStatus;
import com.dreamzhub.ops.model.PaymentMethod;
import com.dreamzhub.ops.model.PaymentStatus;
import com.dreamzhub.ops.model.Product;
import com.dreamzhub.ops.model.ReturnRequest;
import com.dreamzhub.ops.model.ReturnStatus;
import com.dreamzhub.ops.model.Role;
import com.dreamzhub.ops.model.SupportTicket;
import com.dreamzhub.ops.model.TicketPriority;
import com.dreamzhub.ops.model.TicketStatus;
import com.dreamzhub.ops.model.User;
import com.dreamzhub.ops.repository.CustomerRepository;
import com.dreamzhub.ops.repository.OrderRepository;
import com.dreamzhub.ops.repository.ProductRepository;
import com.dreamzhub.ops.repository.ReturnRequestRepository;
import com.dreamzhub.ops.repository.SupportTicketRepository;
import com.dreamzhub.ops.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Component
public class DataSeeder implements ApplicationRunner {

    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final CustomerRepository customerRepository;
    private final OrderRepository orderRepository;
    private final ReturnRequestRepository returnRequestRepository;
    private final SupportTicketRepository ticketRepository;
    private final PasswordEncoder passwordEncoder;
    private final boolean seedEnabled;

    public DataSeeder(UserRepository userRepository,
                      ProductRepository productRepository,
                      CustomerRepository customerRepository,
                      OrderRepository orderRepository,
                      ReturnRequestRepository returnRequestRepository,
                      SupportTicketRepository ticketRepository,
                      PasswordEncoder passwordEncoder,
                      @Value("${app.seed:false}") boolean seedEnabled) {
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.customerRepository = customerRepository;
        this.orderRepository = orderRepository;
        this.returnRequestRepository = returnRequestRepository;
        this.ticketRepository = ticketRepository;
        this.passwordEncoder = passwordEncoder;
        this.seedEnabled = seedEnabled;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!seedEnabled || userRepository.count() > 0) {
            return;
        }

        String demoPassword = passwordEncoder.encode("Password@123");
        User admin = userRepository.save(new User("Suraj Dobale", "admin@demo.com", demoPassword, Role.ADMIN));
        User staff = userRepository.save(new User("Meera Kapoor", "staff@demo.com", demoPassword, Role.STAFF));
        User support = userRepository.save(new User("Arjun Mehta", "support@demo.com", demoPassword, Role.SUPPORT));

        // Products
        Product crackSeal = product("CRACK-SEAL", "Crack Seal Agent", "Home & Kitchen", "699", 30, 5);
        Product rake = product("HEAVY-RAKE", "Japanese Heavy-Duty Rake", "Garden", "489", 24, 5);
        Product tennis = product("TENNIS-TRAINER", "Tennis Trainer Rebound Ball", "Sports", "499", 40, 8);
        Product deskStand = product("DESK-STAND", "Flexible Adjustable Desktop Stand", "Electronics", "899", 18, 4);
        Product kansa = product("KANSA-WAND", "Kansa Face & Head Massage Wand", "Health & Beauty", "799", 12, 3);
        Product doll = product("DOLL-KEY", "Doll Keychain | Collectible", "Toys", "799", 50, 10);
        Product inhaler = product("HERBAL-INHALER", "Hong Thai Herbal Inhaler", "Health", "499", 35, 8);
        Product glasses = product("READING-GLASSES", "Rimless Adaptive Reading Glasses", "Eyewear", "499", 60, 10);
        Product epsom = product("EPSOM-SALT", "Magnesium Epsom Salt", "Health", "499", 22, 5);
        Product sprayGun = product("SPRAY-GUN", "High Pressure Water Spray Gun", "Garden", "499", 2, 5);
        Product domino = product("DOMINO-TRAIN", "Automatic Domino Train Set", "Toys", "1199", 0, 5);
        Product rcCar = product("RC-STUNT-CAR", "360 Rotating RC Stunt Car", "Toys", "1199", 15, 4);
        Product heaterTap = product("WATER-HEATER-TAP", "Digital Water Heater Tap", "Home & Kitchen", "999", 8, 3);

        List<Product> products = List.of(crackSeal, rake, tennis, deskStand, kansa, doll, inhaler, glasses,
                epsom, sprayGun, domino, rcCar, heaterTap);
        productRepository.saveAll(products);

        // Customers
        Customer c1 = customer("Aarav Sharma", "+91 98765 43210", "aarav.sharma@example.com", "Nagpur", "Plot 12, Sonba Nagar, Nagpur");
        Customer c2 = customer("Priya Verma", "+91 98234 56789", "priya.verma@example.com", "Pune", "Flat 4B, Koregaon Park, Pune");
        Customer c3 = customer("Rohan Iyer", "+91 99887 76655", "rohan.iyer@example.com", "Mumbai", "21, Bandra West, Mumbai");
        Customer c4 = customer("Neha Kapoor", "+91 91234 56780", "neha.kapoor@example.com", "Delhi", "B-14, Lajpat Nagar, Delhi");
        Customer c5 = customer("Vikram Singh", "+91 90000 11223", "vikram.singh@example.com", "Bengaluru", "45, Indiranagar, Bengaluru");
        Customer c6 = customer("Ananya Rao", "+91 97654 32109", "ananya.rao@example.com", "Hyderabad", "18, Banjara Hills, Hyderabad");
        Customer c7 = customer("Karan Mehta", "+91 98111 22334", "karan.mehta@example.com", "Chennai", "7, Anna Nagar, Chennai");
        Customer c8 = customer("Sneha Joshi", "+91 98989 87654", "sneha.joshi@example.com", "Kolkata", "33, Salt Lake, Kolkata");


        LocalDateTime now = LocalDateTime.now();
        int seq = 1001;

        // Order 1 - today, COD, PLACED
        Order o1 = order(seq++, c1, PaymentMethod.COD, OrderStatus.PLACED, PaymentStatus.PENDING,
                now, now, null, null, null, null, "Leave at the gate");
        line(o1, crackSeal, 2);
        line(o1, deskStand, 1);
        finalise(o1, now);
        // Order 2 - today-1, UPI, PLACED
        Order o2 = order(seq++, c2, PaymentMethod.UPI, OrderStatus.PLACED, PaymentStatus.PENDING,
                now.minusDays(1), now.minusDays(1), null, null, null, null, null);
        line(o2, sprayGun, 1);
        line(o2, inhaler, 2);
        finalise(o2, now.minusDays(1));
        // Order 3 - today-1, CARD, PACKED
        Order o3 = order(seq++, c3, PaymentMethod.CARD, OrderStatus.PACKED, PaymentStatus.PENDING,
                now.minusDays(1), now.minusDays(1), now.minusDays(1), null, null, null, "Gift wrap requested");
        line(o3, epsom, 3);
        line(o3, rake, 1);
        finalise(o3, now.minusDays(1));
        // Order 4 - today-2, UPI, SHIPPED
        Order o4 = order(seq++, c4, PaymentMethod.UPI, OrderStatus.SHIPPED, PaymentStatus.PENDING,
                now.minusDays(2), now.minusDays(2), now.minusDays(2), now.minusDays(2), null, null, null);
        o4.setCourier("Delhivery");
        o4.setTrackingNumber("DL" + (123456789 + seq));
        line(o4, glasses, 2);
        line(o4, doll, 1);
        finalise(o4, now.minusDays(2));
        // Order 5 - today-2, NETBANKING, DELIVERED, PAID
        Order o5 = order(seq++, c5, PaymentMethod.NETBANKING, OrderStatus.DELIVERED, PaymentStatus.PAID,
                now.minusDays(2), now.minusDays(2), now.minusDays(2), now.minusDays(2), now.minusDays(2), null, null);
        line(o5, rcCar, 1);
        line(o5, domino, 1);
        finalise(o5, now.minusDays(2));
        // Order 6 - today-3, COD, DELIVERED, PAID
        Order o6 = order(seq++, c6, PaymentMethod.COD, OrderStatus.DELIVERED, PaymentStatus.PAID,
                now.minusDays(3), now.minusDays(3), now.minusDays(3), now.minusDays(3), now.minusDays(3), null, "COD receipt collected");
        line(o6, kansa, 2);
        line(o6, sprayGun, 1);
        finalise(o6, now.minusDays(3));
        // Order 7 - today-3, UPI, DELIVERED, PAID
        Order o7 = order(seq++, c7, PaymentMethod.UPI, OrderStatus.DELIVERED, PaymentStatus.PAID,
                now.minusDays(3), now.minusDays(3), now.minusDays(3), now.minusDays(3), now.minusDays(3), null, null);
        line(o7, crackSeal, 1);
        line(o7, rake, 2);
        finalise(o7, now.minusDays(3));
        // Order 8 - today-4, COD, CANCELLED (stock restored, no decrement)
        Order o8 = order(seq++, c8, PaymentMethod.COD, OrderStatus.CANCELLED, PaymentStatus.PENDING,
                now.minusDays(4), now.minusDays(4), null, null, null, now.minusDays(4), "Customer changed mind");
        line(o8, deskStand, 2);
        finaliseWithoutStock(o8, now.minusDays(4));
        // Order 9 - today-5, UPI, will become RETURNED with refund
        Order o9 = order(seq++, c1, PaymentMethod.UPI, OrderStatus.DELIVERED, PaymentStatus.PAID,
                now.minusDays(5), now.minusDays(5), now.minusDays(5), now.minusDays(5), now.minusDays(5), null, null);
        line(o9, inhaler, 1);
        line(o9, epsom, 1);
        finalise(o9, now.minusDays(5));
        // Order 10 - today-6, COD, DELIVERED, PAID (pending return)
        Order o10 = order(seq++, c2, PaymentMethod.COD, OrderStatus.DELIVERED, PaymentStatus.PAID,
                now.minusDays(6), now.minusDays(6), now.minusDays(6), now.minusDays(6), now.minusDays(6), null, null);
        line(o10, glasses, 1);
        finalise(o10, now.minusDays(6));

        orderRepository.saveAll(List.of(o1, o2, o3, o4, o5, o6, o7, o8, o9, o10));

        // Refunded return for o9
        ReturnRequest r1 = new ReturnRequest("RET-" + o9.getOrderNumber(), o9, "Product damaged in transit", o9.getTotalAmount());
        r1.setStatus(ReturnStatus.REFUNDED);
        r1.setNote("Refund processed after inspection");
        r1.touch();
        returnRequestRepository.save(r1);
        o9.setStatus(OrderStatus.RETURNED);
        o9.setPaymentStatus(PaymentStatus.REFUNDED);
        o9.setUpdatedAt(now.minusDays(4));
        // restock o9 items
        for (OrderItem item : o9.getItems()) {
            Product product = item.getProduct();
            product.setStock(product.getStock() + item.getQuantity());
        }
        orderRepository.save(o9);

        // Pending return for o10
        ReturnRequest r2 = new ReturnRequest("RET-" + o10.getOrderNumber(), o10, "Size did not fit", o10.getTotalAmount());
        r2.setStatus(ReturnStatus.REQUESTED);
        returnRequestRepository.save(r2);

        // Tickets
        SupportTicket t1 = new SupportTicket("TKT-OPEN-1", c3, null, "Order arrived with broken seal",
                "The crack seal agent bottle leaked during delivery. Please arrange a replacement.", TicketPriority.HIGH);
        t1.setStatus(TicketStatus.OPEN);
        ticketRepository.save(t1);

        SupportTicket t2 = new SupportTicket("TKT-PROG-2", c5, o9, "Refund status for order",
                "Please confirm when the refund for my returned order will be credited.", TicketPriority.MEDIUM);
        t2.setStatus(TicketStatus.IN_PROGRESS);
        t2.setAssignedTo(support);
        t2.touch();
        ticketRepository.save(t2);

        SupportTicket t3 = new SupportTicket("TKT-RESOLVED-3", c7, null, "Question about shipping charges",
                "Why was shipping free on my last order?", TicketPriority.LOW);
        t3.setStatus(TicketStatus.RESOLVED);
        t3.setResolvedAt(now.minusDays(2));
        t3.touch();
        ticketRepository.save(t3);

        productRepository.saveAll(products);
    }

    private Product product(String sku, String name, String category, String price, int stock, int threshold) {
        Product product = new Product(sku, name, category, new BigDecimal(price), stock, threshold);
        product.setUpdatedAt(LocalDateTime.now().minusDays(1));
        return product;
    }

    private Customer customer(String name, String phone, String email, String city, String address) {
        Customer customer = new Customer(name, phone, email, city, address);
        customerRepository.save(customer);
        return customer;
    }

    private Order order(int seq, Customer customer, PaymentMethod method, OrderStatus status, PaymentStatus paymentStatus,
                       LocalDateTime createdAt, LocalDateTime updatedAt, LocalDateTime packedAt,
                       LocalDateTime shippedAt, LocalDateTime deliveredAt, LocalDateTime cancelledAt, String notes) {
        Order order = new Order();
        order.setOrderNumber("DZH-" + seq);
        order.setCustomer(customer);
        order.setPaymentMethod(method);
        order.setStatus(status);
        order.setPaymentStatus(paymentStatus);
        order.setCreatedAt(createdAt);
        order.setUpdatedAt(updatedAt);
        order.setPackedAt(packedAt);
        order.setShippedAt(shippedAt);
        order.setDeliveredAt(deliveredAt);
        order.setCancelledAt(cancelledAt);
        order.setNotes(notes);
        return order;
    }

    private void line(Order order, Product product, int quantity) {
        OrderItem item = new OrderItem(product, quantity, product.getPrice());
        order.addItem(item);
    }

    private void finalise(Order order, LocalDateTime createdAt) {
        BigDecimal subtotal = BigDecimal.ZERO;
        for (OrderItem item : order.getItems()) {
            subtotal = subtotal.add(item.getLineTotal());
            Product product = item.getProduct();
            product.setStock(product.getStock() - item.getQuantity());
        }
        BigDecimal shippingFee = subtotal.compareTo(new BigDecimal("499.00")) >= 0
                ? BigDecimal.ZERO : new BigDecimal("49.00");
        BigDecimal total = subtotal.add(shippingFee);
        order.setSubtotal(subtotal.setScale(2, java.math.RoundingMode.HALF_UP));
        order.setShippingFee(shippingFee.setScale(2, java.math.RoundingMode.HALF_UP));
        order.setTotalAmount(total.setScale(2, java.math.RoundingMode.HALF_UP));
        order.setCodAmount(order.getPaymentMethod() == PaymentMethod.COD ? order.getTotalAmount() : BigDecimal.ZERO.setScale(2));
        order.setCreatedAt(createdAt);
        order.setUpdatedAt(createdAt);
    }

    private void finaliseWithoutStock(Order order, LocalDateTime createdAt) {
        BigDecimal subtotal = BigDecimal.ZERO;
        for (OrderItem item : order.getItems()) {
            subtotal = subtotal.add(item.getLineTotal());
        }
        BigDecimal shippingFee = subtotal.compareTo(new BigDecimal("499.00")) >= 0
                ? BigDecimal.ZERO : new BigDecimal("49.00");
        BigDecimal total = subtotal.add(shippingFee);
        order.setSubtotal(subtotal.setScale(2, java.math.RoundingMode.HALF_UP));
        order.setShippingFee(shippingFee.setScale(2, java.math.RoundingMode.HALF_UP));
        order.setTotalAmount(total.setScale(2, java.math.RoundingMode.HALF_UP));
        order.setCodAmount(order.getPaymentMethod() == PaymentMethod.COD ? order.getTotalAmount() : BigDecimal.ZERO.setScale(2));
        order.setCreatedAt(createdAt);
        order.setUpdatedAt(createdAt);
    }
}
