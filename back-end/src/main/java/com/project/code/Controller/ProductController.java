package com.project.code.Controller;

import com.project.code.Model.Inventory;
import com.project.code.Model.Product;
import com.project.code.Repo.InventoryRepository;
import com.project.code.Repo.ProductRepository;
import com.project.code.Service.ServiceClass;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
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

@RestController
@RequestMapping("/product")
public class ProductController {

    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final ServiceClass serviceClass;

    @Autowired
    public ProductController(ProductRepository productRepository, InventoryRepository inventoryRepository,
                             ServiceClass serviceClass) {
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
        this.serviceClass = serviceClass;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> addProduct(@Valid @RequestBody Product request) {
        if (!serviceClass.validateProduct(request)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A product with this name already exists");
        }
        saveDetails(new Product(), request);
        return Map.of("message", "Product added successfully");
    }

    @GetMapping({"/{id}", "/product/{id}"})
    public Map<String, Object> getProductbyId(@PathVariable("id") Long id) {
        return Map.of("products", ProductView.from(findProduct(id)));
    }

    @PutMapping
    public Map<String, Object> updateProduct(@Valid @RequestBody Product request) {
        if (request.getId() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A valid product ID is required");
        }
        saveDetails(findProduct(request.getId()), request);
        return Map.of("message", "Product updated successfully");
    }

    @GetMapping("/category/{name}/{category}")
    public Map<String, Object> filterbyCategoryProduct(@PathVariable("name") String name,
                                                       @PathVariable("category") String category) {
        List<Product> products = "null".equals(category) ? productRepository.findAll()
                : productRepository.findByCategory(category);
        return Map.of("products", matchingNames(products, name));
    }

    @GetMapping
    public Map<String, Object> listProduct() {
        return Map.of("products", productRepository.findAll().stream().map(ProductView::from).toList());
    }

    @GetMapping("/filter/{category}/{storeid}")
    @Transactional(readOnly = true)
    public Map<String, Object> getProductbyCategoryAndStoreId(@PathVariable("category") String category,
                                                             @PathVariable("storeid") Long storeId) {
        List<ProductView> products = inventoryRepository.findByStore_Id(storeId).stream()
                .map(Inventory::getProduct)
                .filter(product -> product != null && category.equals(product.getCategory()))
                .map(ProductView::from).distinct().toList();
        return Map.of("product", products);
    }

    @DeleteMapping("/{id}")
    @Transactional
    public Map<String, Object> deleteProduct(@PathVariable("id") Long id) {
        if (!serviceClass.ValidateProductId(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found");
        }
        try {
            inventoryRepository.deleteByProductId(id);
            inventoryRepository.flush();
            productRepository.deleteById(id);
            productRepository.flush();
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The product is still referenced by another record", exception);
        }
        return Map.of("message", "Product deleted successfully");
    }

    @GetMapping("/searchProduct/{name}")
    public Map<String, Object> searchProduct(@PathVariable("name") String name) {
        return Map.of("products", matchingNames(productRepository.findAll(), name));
    }

    private Product findProduct(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
    }

    private void saveDetails(Product product, Product request) {
        product.setName(request.getName());
        product.setCategory(request.getCategory());
        product.setPrice(request.getPrice());
        product.setSku(request.getSku());
        try {
            productRepository.save(product);
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The product could not be saved. Check that the SKU is unique.", exception);
        }
    }

    private List<ProductView> matchingNames(List<Product> products, String name) {
        String term = name.toLowerCase(Locale.ROOT);
        return products.stream()
                .filter(product -> "null".equals(name) || (product.getName() != null
                        && product.getName().toLowerCase(Locale.ROOT).contains(term)))
                .map(ProductView::from).toList();
    }

    public record ProductView(long id, String name, String category, Double price, String sku) {
        static ProductView from(Product product) {
            return new ProductView(product.getId(), product.getName(), product.getCategory(),
                    product.getPrice(), product.getSku());
        }
    }
}
