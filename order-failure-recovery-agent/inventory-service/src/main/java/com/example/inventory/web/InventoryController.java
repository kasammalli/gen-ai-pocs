package com.example.inventory.web;

import com.example.inventory.model.InventoryBucket;
import com.example.inventory.service.InventoryService;
import com.example.inventory.web.dto.AdjustInventoryRequest;
import com.example.inventory.web.dto.AllocateRequest;
import com.example.inventory.web.dto.AtpRequest;
import com.example.inventory.web.dto.AtpResponse;
import com.example.inventory.web.dto.CreateInventoryRequest;
import com.example.inventory.web.dto.UpdateInventoryRequest;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/inventory")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @PostMapping("/create")
    public Map<String, Object> createInventory(@Valid @RequestBody CreateInventoryRequest req) {
        var row = inventoryService.createInventory(req);
        return Map.of(
                "itemId", row.getItemId(),
                "fulfilmentNode", row.getFulfilmentNode(),
                "bucket", row.getBucket().name(),
                "quantity", row.getQuantity());
    }

    @PutMapping("/update")
    public Map<String, Object> updateInventory(@Valid @RequestBody UpdateInventoryRequest req) {
        var row = inventoryService.updateInventory(req);
        return Map.of(
                "itemId", row.getItemId(),
                "fulfilmentNode", row.getFulfilmentNode(),
                "bucket", row.getBucket().name(),
                "quantity", row.getQuantity());
    }

    @PostMapping("/adjust")
    public Map<String, Object> adjustInventory(@Valid @RequestBody AdjustInventoryRequest req) {
        var row = inventoryService.adjustInventory(req.itemId(), req.fulfilmentNode(), req.bucket(), req.delta());
        return Map.of(
                "itemId", row.getItemId(),
                "fulfilmentNode", row.getFulfilmentNode(),
                "bucket", row.getBucket().name(),
                "quantity", row.getQuantity());
    }

    @PostMapping("/allocate")
    public InventoryService.AllocateResult allocate(@Valid @RequestBody AllocateRequest req) {
        return inventoryService.allocateInventory(req);
    }

    @GetMapping("/check")
    public Map<String, Object> checkInventory(
            @RequestParam("itemId") String itemId,
            @RequestParam("fulfilmentNode") String fulfilmentNode,
            @RequestParam("bucket") InventoryBucket bucket) {
        long qty = inventoryService.checkInventory(itemId, fulfilmentNode, bucket);
        return Map.of("itemId", itemId, "fulfilmentNode", fulfilmentNode, "bucket", bucket.name(), "quantity", qty);
    }

    @PostMapping("/atp")
    public AtpResponse atp(@RequestBody AtpRequest req) {
        return inventoryService.getAvailableToPromise(req);
    }
}
