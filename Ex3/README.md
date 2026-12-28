# Bài tập 3 (SS12): Chống "bán lố" (Overselling) bằng Redis Distributed Lock

## Nội dung chính
- Dịch vụ `flash-sale-service` (port `8084`) sử dụng **Redisson** (`RedissonClient`, `RLock`) để tạo khóa phân tán với key **`lock:product:{id}`**.
- Trong hàm `FlashSaleService.purchaseProduct(...)`:
  - Luồng phải giành được khóa `lock:product:{id}` qua `tryLock(...)` mới được đọc tồn kho và trừ số lượng trong DB (`TransactionTemplate`).
  - Luôn giải phóng khóa (`lock.unlock()`) trong khối `finally` khi `lock.isHeldByCurrentThread()` để tránh deadlock / treo hệ thống.
- Khi 100 người cùng bấm mua 1 sản phẩm Flash Sale chỉ còn `1` (hoặc `N`) món trong kho: đúng `1` (hoặc `N`) người mua thành công, tất cả những người còn lại nhận thông báo **`"Sản phẩm đã hết hàng"`**, tồn kho cuối luôn là `0`.

## Cách chạy và kiểm tra
1. Khởi động Redis và PostgreSQL:
   ```bash
   docker compose up -d
   ```
2. Khởi động `flash-sale-service`:
   ```bash
   cd flash-sale-service
   mvn spring-boot:run
   ```
   Sản phẩm Flash Sale `id = 1` được khởi tạo với `stock = 1`.
3. Chạy mô phỏng Flash Sale với 100 người mua cùng lúc:
   ```bash
   curl -X POST "http://localhost:8084/api/v1/flash-sale/products/1/simulate?users=100"
   ```
   Kết quả: `successCount: 1`, `outOfStockCount: 99`, `remainingStock: 0`.
4. Thử lại với tồn kho `5`:
   ```bash
   curl -X POST "http://localhost:8084/api/v1/flash-sale/products/1/reset-stock?stock=5"
   curl -X POST "http://localhost:8084/api/v1/flash-sale/products/1/simulate?users=100"
   ```
   Kết quả: `successCount: 5`, `outOfStockCount: 95`, `remainingStock: 0`.
