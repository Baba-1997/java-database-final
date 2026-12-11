package com.project.code.Service;

import com.project.code.Model.Customer;
import com.project.code.Model.Inventory;
import com.project.code.Model.OrderDetails;
import com.project.code.Model.OrderItem;
import com.project.code.Model.PlaceOrderRequestDTO;
import com.project.code.Model.PurchaseProductDTO;
import com.project.code.Model.Store;
import com.project.code.Repo.CustomerRepository;
import com.project.code.Repo.InventoryRepository;
import com.project.code.Repo.OrderDetailsRepository;
import com.project.code.Repo.OrderItemRepository;
import com.project.code.Repo.StoreRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;

@Service
public class OrderService {

    private final CustomerRepository customerRepository;
    private final StoreRepository storeRepository;
    private final OrderDetailsRepository orderDetailsRepository;
    private final InventoryRepository inventoryRepository;
    private final OrderItemRepository orderItemRepository;

    public OrderService(CustomerRepository customerRepository,
                        StoreRepository storeRepository,
                        OrderDetailsRepository orderDetailsRepository,
                        InventoryRepository inventoryRepository,
                        OrderItemRepository orderItemRepository) {
        this.customerRepository = customerRepository;
        this.storeRepository = storeRepository;
        this.orderDetailsRepository = orderDetailsRepository;
        this.inventoryRepository = inventoryRepository;
        this.orderItemRepository = orderItemRepository;
    }

    @Transactional
    public void saveOrder(PlaceOrderRequestDTO request) {
        List<PurchaseProductDTO> products = request.getPurchaseProduct();
        if (products == null || products.isEmpty()) {
            throw new IllegalArgumentException("An order must contain at least one product");
        }

        Long storeId = request.getStoreId();
        if (storeId == null) {
            throw new IllegalArgumentException("Store ID is required");
        }
        Store store = storeRepository.findById(storeId)
                .orElseThrow(() -> new IllegalArgumentException("Store not found: " + storeId));

        Customer customer = findOrCreateCustomer(request);
        OrderDetails order = orderDetailsRepository.save(
                new OrderDetails(customer, store, 0.0, LocalDateTime.now()));

        double total = 0.0;
        for (PurchaseProductDTO purchase : products) {
            if (purchase == null || purchase.getId() == null
                    || purchase.getQuantity() == null || purchase.getQuantity() <= 0) {
                throw new IllegalArgumentException("Product ID and a positive quantity are required");
            }

            Long productId = purchase.getId();
            int quantity = purchase.getQuantity();
            Inventory inventory = inventoryRepository.findForUpdate(productId, storeId);
            if (inventory == null || inventory.getStockLevel() == null
                    || inventory.getStockLevel() < quantity) {
                throw new IllegalStateException("Insufficient stock for product: " + productId);
            }

            Double price = inventory.getProduct().getPrice();
            inventory.setStockLevel(inventory.getStockLevel() - quantity);
            inventoryRepository.save(inventory);
            orderItemRepository.save(new OrderItem(order, inventory.getProduct(), quantity, price));
            total += price * quantity;
        }

        order.setTotalPrice(total);
        orderDetailsRepository.save(order);
    }

    private Customer findOrCreateCustomer(PlaceOrderRequestDTO request) {
        String email = request.getCustomerEmail();
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Customer email is required");
        }

        Customer customer = customerRepository.findByEmail(email);
        if (customer != null) {
            return customer;
        }
        if (request.getCustomerName() == null || request.getCustomerPhone() == null) {
            throw new IllegalArgumentException("Customer name and phone are required");
        }

        customer = new Customer();
        customer.setName(request.getCustomerName());
        customer.setEmail(email);
        customer.setPhone(request.getCustomerPhone());
        return customerRepository.save(customer);
    }
}
