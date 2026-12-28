package com.ecommerce.flashsale.dto;

public class PurchaseResponse {

    private String buyer;
    private Long productId;
    private boolean success;
    private String message;
    private Integer remainingStock;

    public PurchaseResponse() {
    }

    public PurchaseResponse(String buyer, Long productId, boolean success, String message, Integer remainingStock) {
        this.buyer = buyer;
        this.productId = productId;
        this.success = success;
        this.message = message;
        this.remainingStock = remainingStock;
    }

    public String getBuyer() {
        return buyer;
    }

    public Long getProductId() {
        return productId;
    }

    public boolean isSuccess() {
        return success;
    }

    public String getMessage() {
        return message;
    }

    public Integer getRemainingStock() {
        return remainingStock;
    }
}
