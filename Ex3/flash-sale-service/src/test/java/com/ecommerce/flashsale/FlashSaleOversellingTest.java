package com.ecommerce.flashsale;

import com.ecommerce.flashsale.entity.FlashSaleProduct;
import com.ecommerce.flashsale.repository.FlashSaleProductRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "app.redisson.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:flash_sale_ss12_ex3;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class FlashSaleOversellingTest {

    static final Set<String> LOCK_KEYS_USED = ConcurrentHashMap.newKeySet();
    static final AtomicInteger LOCK_ACQUIRES = new AtomicInteger();
    static final AtomicInteger LOCK_RELEASES = new AtomicInteger();

    @TestConfiguration
    static class InMemoryRedissonTestConfig {
        @Bean
        RedissonClient redissonClient() {
            ConcurrentHashMap<String, ReentrantLock> locks = new ConcurrentHashMap<>();
            RedissonClient client = Mockito.mock(RedissonClient.class);

            when(client.getLock(anyString())).thenAnswer(inv -> {
                String key = inv.getArgument(0, String.class);
                LOCK_KEYS_USED.add(key);
                ReentrantLock reentrantLock = locks.computeIfAbsent(key, k -> new ReentrantLock(true));

                RLock rLock = Mockito.mock(RLock.class);
                when(rLock.tryLock(anyLong(), anyLong(), any(TimeUnit.class))).thenAnswer(lockInv -> {
                    long wait = lockInv.getArgument(0, Long.class);
                    TimeUnit unit = lockInv.getArgument(2, TimeUnit.class);
                    boolean ok = reentrantLock.tryLock(wait, unit);
                    if (ok) {
                        LOCK_ACQUIRES.incrementAndGet();
                    }
                    return ok;
                });
                when(rLock.isHeldByCurrentThread()).thenAnswer(heldInv -> reentrantLock.isHeldByCurrentThread());
                doAnswer(unlockInv -> {
                    reentrantLock.unlock();
                    LOCK_RELEASES.incrementAndGet();
                    return null;
                }).when(rLock).unlock();
                return rLock;
            });

            return client;
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private FlashSaleProductRepository productRepository;

    @Test
    void hundredConcurrentUsersForOneItemOnlyOneSucceedsAndNoOverselling() throws Exception {
        LOCK_KEYS_USED.clear();
        LOCK_ACQUIRES.set(0);
        LOCK_RELEASES.set(0);

        mockMvc.perform(post("/api/v1/flash-sale/products/1/reset-stock").param("stock", "1"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/flash-sale/products/1/simulate").param("users", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lockKey").value("lock:product:1"))
                .andExpect(jsonPath("$.initialStock").value(1))
                .andExpect(jsonPath("$.totalConcurrentUsers").value(100))
                .andExpect(jsonPath("$.successCount").value(1))
                .andExpect(jsonPath("$.outOfStockCount").value(99))
                .andExpect(jsonPath("$.remainingStock").value(0))
                .andExpect(jsonPath("$.sampleFailureMessage").value("Sản phẩm đã hết hàng"));

        FlashSaleProduct product = productRepository.findById(1L).orElseThrow();
        assertThat(product.getStock()).isEqualTo(0);
        assertThat(LOCK_KEYS_USED).containsOnly("lock:product:1");
        assertThat(LOCK_ACQUIRES.get()).isEqualTo(100);
        assertThat(LOCK_RELEASES.get()).isEqualTo(100);
    }

    @Test
    void hundredConcurrentUsersForFiveItemsExactlyFiveSucceed() throws Exception {
        mockMvc.perform(post("/api/v1/flash-sale/products/1/reset-stock").param("stock", "5"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/flash-sale/products/1/simulate").param("users", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.initialStock").value(5))
                .andExpect(jsonPath("$.successCount").value(5))
                .andExpect(jsonPath("$.outOfStockCount").value(95))
                .andExpect(jsonPath("$.remainingStock").value(0));

        assertThat(productRepository.findById(1L).orElseThrow().getStock()).isEqualTo(0);
    }
}
