package com.ecommerce.flashsale.repository;

import com.ecommerce.flashsale.entity.FlashSaleProduct;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FlashSaleProductRepository extends JpaRepository<FlashSaleProduct, Long> {
}
