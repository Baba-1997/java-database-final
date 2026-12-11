package com.project.code.Controller;

import com.project.code.Model.Customer;
import com.project.code.Model.Review;
import com.project.code.Repo.CustomerRepository;
import com.project.code.Repo.ReviewRepository;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/reviews")
public class ReviewController {

    private final ReviewRepository reviewRepository;
    private final CustomerRepository customerRepository;

    @Autowired
    public ReviewController(ReviewRepository reviewRepository, CustomerRepository customerRepository) {
        this.reviewRepository = reviewRepository;
        this.customerRepository = customerRepository;
    }

    @GetMapping("/{storeId}/{productId}")
    public Map<String, Object> getReviews(@PathVariable("storeId") Long storeId,
                                          @PathVariable("productId") Long productId) {
        List<ReviewResponse> reviews = reviewRepository.findByStoreIdAndProductId(storeId, productId)
                .stream().map(this::toReviewResponse).toList();
        return Map.of("reviews", reviews);
    }

    private ReviewResponse toReviewResponse(Review review) {
        Long customerId = review.getCustomerId();
        String name = customerId == null ? "Unknown customer" : customerRepository.findById(customerId)
                .map(Customer::getName).orElse("Unknown customer");
        return new ReviewResponse(review.getComment(), review.getRating(), name);
    }

    public record ReviewResponse(String comment, Integer rating, String customerName) {
    }
}
