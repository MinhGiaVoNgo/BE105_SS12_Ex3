package com.ecommerce.flashsale.controller;

import com.ecommerce.flashsale.dto.PurchaseResponse;
import com.ecommerce.flashsale.entity.FlashSaleProduct;
import com.ecommerce.flashsale.service.FlashSaleService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

@RestController
@RequestMapping("/api/v1/flash-sale/products")
public class FlashSaleController {

    private final FlashSaleService flashSaleService;

    public FlashSaleController(FlashSaleService flashSaleService) {
        this.flashSaleService = flashSaleService;
    }

    @GetMapping("/{id}")
    public FlashSaleProduct getProduct(@PathVariable Long id) {
        return flashSaleService.getProduct(id);
    }

    @PostMapping("/{id}/buy")
    public ResponseEntity<PurchaseResponse> buyProduct(
            @PathVariable Long id,
            @RequestParam(defaultValue = "Khách hàng") String buyer,
            @RequestParam(defaultValue = "1") int quantity) {
        return ResponseEntity.ok(flashSaleService.purchaseProduct(id, buyer, quantity));
    }

    @PostMapping("/{id}/simulate")
    public ResponseEntity<Map<String, Object>> simulateFlashSale(
            @PathVariable Long id,
            @RequestParam(defaultValue = "100") int users) throws Exception {
        int initialStock = flashSaleService.getProduct(id).getStock();
        ExecutorService executor = Executors.newFixedThreadPool(Math.min(users, 100));
        CountDownLatch readyLatch = new CountDownLatch(users);
        CountDownLatch startGate = new CountDownLatch(1);

        try {
            List<Future<PurchaseResponse>> futures = new ArrayList<>(users);
            for (int i = 1; i <= users; i++) {
                final String buyer = "User-" + i;
                futures.add(executor.submit(() -> {
                    readyLatch.countDown();
                    startGate.await();
                    return flashSaleService.purchaseProduct(id, buyer, 1);
                }));
            }

            readyLatch.await();
            startGate.countDown();

            List<PurchaseResponse> responses = new ArrayList<>(users);
            for (Future<PurchaseResponse> future : futures) {
                responses.add(future.get());
            }

            List<String> winners = responses.stream()
                    .filter(PurchaseResponse::isSuccess)
                    .map(PurchaseResponse::getBuyer)
                    .toList();
            long outOfStockCount = responses.stream()
                    .filter(r -> !r.isSuccess() && "Sản phẩm đã hết hàng".equals(r.getMessage()))
                    .count();
            int remainingStock = flashSaleService.getProduct(id).getStock();

            Map<String, Object> summary = new LinkedHashMap<>();
            summary.put("productId", id);
            summary.put("lockKey", "lock:product:" + id);
            summary.put("initialStock", initialStock);
            summary.put("totalConcurrentUsers", users);
            summary.put("successCount", winners.size());
            summary.put("outOfStockCount", outOfStockCount);
            summary.put("remainingStock", remainingStock);
            summary.put("winners", winners);
            summary.put("sampleFailureMessage", responses.stream()
                    .filter(r -> !r.isSuccess())
                    .map(PurchaseResponse::getMessage)
                    .findFirst()
                    .orElse(null));
            return ResponseEntity.ok(summary);
        } finally {
            executor.shutdownNow();
        }
    }

    @PostMapping("/{id}/reset-stock")
    public FlashSaleProduct resetStock(@PathVariable Long id, @RequestParam(defaultValue = "1") int stock) {
        return flashSaleService.resetStock(id, stock);
    }
}
