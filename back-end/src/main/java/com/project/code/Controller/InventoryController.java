package com.project.code.Controller;

import com.project.code.Model.Inventory;
import com.project.code.Model.Product;
import com.project.code.Model.Store;
import com.project.code.Repo.InventoryRepository;
import com.project.code.Repo.ProductRepository;
import com.project.code.Repo.StoreRepository;
import com.project.code.Service.ServiceClass;
import org.springframework.dao.DataIntegrityViolationException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;

@RestController
@RequestMapping("/inventory")
public class InventoryController {

    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final StoreRepository storeRepository;
    private final ServiceClass serviceClass;

    public InventoryController(ProductRepository productRepository, InventoryRepository inventoryRepository,
                               StoreRepository storeRepository, ServiceClass serviceClass) {
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
        this.storeRepository = storeRepository;
        this.serviceClass = serviceClass;
    }

    @PutMapping
    @Transactional
    public Map<String, String> updateInventory(@RequestBody UpdateRequest request) {
        if (request.product() == null || request.product().id() == null || request.inventory() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Product ID and inventory are required");
        }

        ProductUpdate productUpdate = request.product();
        Long productId = productUpdate.id();
        Long storeId = requireId(request.inventory().store(), "Store");
        Integer stockLevel = requireStockLevel(request.inventory().stockLevel());

        if (!serviceClass.ValidateProductId(productId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found");
        }

        Inventory inventory = inventoryRepository.findForUpdate(productId, storeId);
        if (inventory == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "No inventory data available for this product and store");
        }

        Product product = inventory.getProduct();
        if (productUpdate.name() != null) {
            product.setName(productUpdate.name());
        }
        if (productUpdate.category() != null) {
            product.setCategory(productUpdate.category());
        }
        if (productUpdate.price() != null) {
            product.setPrice(productUpdate.price());
        }
        if (productUpdate.sku() != null) {
            product.setSku(productUpdate.sku());
        }

        inventory.setStockLevel(stockLevel);
        try {
            inventoryRepository.saveAndFlush(inventory);
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Inventory update conflicts with existing product data", exception);
        }
        return Map.of("message", "Inventory updated successfully");
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Map<String, String> saveInventory(@RequestBody InventoryRequest request) {
        Long productId = requireId(request.product(), "Product");
        Long storeId = requireId(request.store(), "Store");
        Integer quantity = requireStockLevel(request.stockLevel());

        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
        Store store = storeRepository.findById(storeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Store not found"));

        Inventory inventory = new Inventory(product, store, quantity);
        if (!serviceClass.validateInventory(inventory)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Inventory already exists for this store");
        }
        inventoryRepository.save(inventory);
        return Map.of("message", "Inventory saved successfully");
    }

    @GetMapping("/{storeId}")
    @Transactional(readOnly = true)
    public Map<String, List<StoreProduct>> getAllProducts(@PathVariable("storeId") Long storeId) {
        return Map.of("products", storeProducts(storeId));
    }

    @GetMapping("/filter/{category}/{name}/{storeId}")
    @Transactional(readOnly = true)
    public Map<String, List<StoreProduct>> getProductName(@PathVariable("category") String category,
                                                          @PathVariable("name") String name,
                                                          @PathVariable("storeId") Long storeId) {
        String term = name.toLowerCase(Locale.ROOT);
        List<StoreProduct> products = storeProducts(storeId).stream()
                .filter(product -> "null".equals(category) || category.equals(product.category()))
                .filter(product -> "null".equals(name) || product.name().toLowerCase(Locale.ROOT).contains(term))
                .toList();
        return Map.of("product", products);
    }

    @GetMapping("/filter")
    public Map<String, List<ProductController.ProductView>> filterByQuery(
            @RequestParam(name = "category", defaultValue = "null") String category,
            @RequestParam(name = "name", defaultValue = "null") String name) {
        List<Product> products = "null".equals(category) ? productRepository.findAll()
                : productRepository.findByCategory(category);
        return Map.of("product", products.stream()
                .filter(product -> "null".equals(name) || name.equals(product.getName()))
                .map(ProductController.ProductView::from).toList());
    }

    @GetMapping("/search/{name}/{storeId}")
    public Map<String, List<ProductController.ProductView>> searchProduct(@PathVariable("name") String name,
                                                                           @PathVariable("storeId") Long storeId) {
        return Map.of("product", productRepository.findByNameLike(storeId, name).stream()
                .map(ProductController.ProductView::from).toList());
    }

    @GetMapping("/search")
    public Map<String, List<ProductController.ProductView>> searchByQuery(@RequestParam("name") String name,
                                                                          @RequestParam("storeId") Long storeId) {
        return searchProduct(name, storeId);
    }

    @DeleteMapping("/{productId}")
    @Transactional
    public Map<String, Object> removeProduct(@PathVariable("productId") Long productId) {
        if (!serviceClass.ValidateProductId(productId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found");
        }

        try {
            inventoryRepository.deleteByProductId(productId);
            inventoryRepository.flush();
            productRepository.deleteById(productId);
            productRepository.flush();
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The product is still referenced by another record", exception);
        }
        return Map.of("message", "Product deleted successfully");
    }

    @GetMapping("/validate/{quantity}/{storeId}/{productId}")
    public boolean validateQuantity(@PathVariable("quantity") int quantity,
                                    @PathVariable("storeId") Long storeId,
                                    @PathVariable("productId") Long productId) {
        if (quantity <= 0) {
            return false;
        }

        Inventory inventory = inventoryRepository.findByProductIdAndStoreId(productId, storeId);
        return inventory != null && inventory.getStockLevel() != null && inventory.getStockLevel() >= quantity;
    }

    @GetMapping("/validate-quantity")
    public boolean validateQuantityByQuery(@RequestParam("quantity") int quantity,
                                           @RequestParam("storeId") Long storeId,
                                           @RequestParam("productId") Long productId) {
        return validateQuantity(quantity, storeId, productId);
    }

    private List<StoreProduct> storeProducts(Long storeId) {
        return inventoryRepository.findByStore_Id(storeId).stream()
                .filter(inventory -> inventory.getProduct() != null)
                .map(inventory -> {
                    Product product = inventory.getProduct();
                    return new StoreProduct(product.getId(), product.getName(), product.getCategory(),
                            product.getPrice(), product.getSku(),
                            List.of(new Stock(inventory.getId(), inventory.getStockLevel())));
                }).toList();
    }

    private Long requireId(IdReference reference, String label) {
        if (reference == null || reference.id() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + " ID is required");
        }
        return reference.id();
    }

    private Integer requireStockLevel(Integer stock) {
        if (stock == null || stock < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Stock level must be zero or greater");
        }
        return stock;
    }

    public record IdReference(Long id) {}
    public record ProductUpdate(Long id, String name, String category, Double price, String sku) {}
    public record InventoryRequest(IdReference product, IdReference store, Integer stockLevel) {}
    public record UpdateRequest(ProductUpdate product, InventoryRequest inventory) {}
    public record Stock(long id, Integer stockLevel) {}
    public record StoreProduct(long id, String name, String category, Double price,
                               String sku, List<Stock> inventory) {}
}
