package com.project.code.Repo;

import com.project.code.Model.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, Long> {
    List<Product> findByCategory(String category);

    List<Product> findByPriceBetween(Double minPrice, Double maxPrice);

    Product findBySku(String sku);

    Product findByName(String name);

    @Query("""
            SELECT DISTINCT p
            FROM Product p JOIN p.inventory i
            WHERE i.store.id = :storeId AND p.name LIKE CONCAT('%', :pname, '%')
            """)
    List<Product> findByNameLike(@Param("storeId") Long storeId,
                                 @Param("pname") String pname);
}
