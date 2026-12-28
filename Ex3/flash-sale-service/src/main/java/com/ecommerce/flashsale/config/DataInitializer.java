package com.ecommerce.flashsale.config;

import com.ecommerce.flashsale.entity.FlashSaleProduct;
import com.ecommerce.flashsale.repository.FlashSaleProductRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class DataInitializer implements CommandLineRunner {

    private final FlashSaleProductRepository productRepository;

    public DataInitializer(FlashSaleProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    @Override
    public void run(String... args) {
        if (productRepository.count() == 0) {
            productRepository.save(new FlashSaleProduct(
                    null,
                    "iPhone 16 Pro Max Flash Sale 1K",
                    new BigDecimal("1000"),
                    1
            ));
        }
    }
}
