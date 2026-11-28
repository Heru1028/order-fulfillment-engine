package com.herubey.fulfillment.inventory;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
public class InventoryController {

    private final InventoryService inventoryService;

    public record RestockRequest(@Min(1) int quantity) {}

    @GetMapping
    public List<Product> list() {
        return inventoryService.listProducts();
    }

    @PostMapping("/{productId}/restock")
    public Product restock(@PathVariable UUID productId, @Valid @RequestBody RestockRequest request) {
        return inventoryService.restock(productId, request.quantity());
    }
}
