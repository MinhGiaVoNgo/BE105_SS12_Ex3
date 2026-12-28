package com.ecommerce.flashsale.service;

import com.ecommerce.flashsale.dto.PurchaseResponse;
import com.ecommerce.flashsale.entity.FlashSaleProduct;
import com.ecommerce.flashsale.repository.FlashSaleProductRepository;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.concurrent.TimeUnit;

@Service
public class FlashSaleService {

    private static final Logger log = LoggerFactory.getLogger(FlashSaleService.class);

    public static final long WAIT_TIME_SECONDS = 10L;
    public static final long LEASE_TIME_SECONDS = 5L;

    private final RedissonClient redissonClient;
    private final FlashSaleProductRepository productRepository;
    private final TransactionTemplate transactionTemplate;

    public FlashSaleService(RedissonClient redissonClient,
                            FlashSaleProductRepository productRepository,
                            TransactionTemplate transactionTemplate) {
        this.redissonClient = redissonClient;
        this.productRepository = productRepository;
        this.transactionTemplate = transactionTemplate;
    }

    public PurchaseResponse purchaseProduct(Long productId, String buyerName, int quantity) {
        String lockKey = "lock:product:" + productId;
        RLock lock = redissonClient.getLock(lockKey);
        boolean acquired = false;

        try {
            acquired = lock.tryLock(WAIT_TIME_SECONDS, LEASE_TIME_SECONDS, TimeUnit.SECONDS);
            if (!acquired) {
                return new PurchaseResponse(buyerName, productId, false,
                        "Hệ thống đang quá tải, vui lòng thử lại sau", null);
            }

            return transactionTemplate.execute(status -> {
                FlashSaleProduct product = productRepository.findById(productId)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND, "Không tìm thấy sản phẩm id=" + productId));

                if (product.getStock() < quantity) {
                    return new PurchaseResponse(buyerName, productId, false,
                            "Sản phẩm đã hết hàng", product.getStock());
                }

                product.setStock(product.getStock() - quantity);
                productRepository.saveAndFlush(product);

                log.info("[FlashSale] {} đã săn thành công {} x '{}' (tồn kho còn lại: {})",
                        buyerName, quantity, product.getName(), product.getStock());
                return new PurchaseResponse(buyerName, productId, true,
                        "Đặt mua Flash Sale thành công!", product.getStock());
            });
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new PurchaseResponse(buyerName, productId, false,
                    "Yêu cầu bị gián đoạn", null);
        } finally {
            if (acquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    public FlashSaleProduct getProduct(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy sản phẩm id=" + id));
    }

    public FlashSaleProduct resetStock(Long id, int stock) {
        return transactionTemplate.execute(status -> {
            FlashSaleProduct product = getProduct(id);
            product.setStock(stock);
            return productRepository.save(product);
        });
    }
}
