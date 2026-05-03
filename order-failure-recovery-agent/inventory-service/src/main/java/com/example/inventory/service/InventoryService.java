package com.example.inventory.service;

import com.example.inventory.entity.InventoryBalance;
import com.example.inventory.model.InventoryBucket;
import com.example.inventory.repo.InventoryBalanceRepository;
import com.example.inventory.web.dto.AllocateRequest;
import com.example.inventory.web.dto.AtpRequest;
import com.example.inventory.web.dto.AtpResponse;
import com.example.inventory.web.dto.AtpRow;
import com.example.inventory.web.dto.CreateInventoryRequest;
import com.example.inventory.web.dto.UpdateInventoryRequest;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class InventoryService {

    private final InventoryBalanceRepository repo;

    public InventoryService(InventoryBalanceRepository repo) {
        this.repo = repo;
    }

    public InventoryBalance createInventory(CreateInventoryRequest req) {
        InventoryBalance row = new InventoryBalance();
        row.setItemId(req.itemId());
        row.setFulfilmentNode(req.fulfilmentNode());
        row.setBucket(req.bucket());
        row.setQuantity(req.quantity());
        return repo.save(row);
    }

    public InventoryBalance updateInventory(UpdateInventoryRequest req) {
        InventoryBalance row = repo
                .findByItemIdAndFulfilmentNodeAndBucket(req.itemId(), req.fulfilmentNode(), req.bucket())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Inventory row not found"));
        row.setQuantity(req.quantity());
        return repo.save(row);
    }

    public InventoryBalance adjustInventory(String itemId, String fulfilmentNode, InventoryBucket bucket, long delta) {
        InventoryBalance row = repo
                .findByItemIdAndFulfilmentNodeAndBucket(itemId, fulfilmentNode, bucket)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Inventory row not found"));
        long next = row.getQuantity() + delta;
        if (next < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Insufficient quantity after adjustment");
        }
        row.setQuantity(next);
        return repo.save(row);
    }

    /**
     * Moves quantity from onhand to allocated for the given item/node.
     */
    public AllocateResult allocateInventory(AllocateRequest req) {
        InventoryBalance onhand = repo
                .findByItemIdAndFulfilmentNodeAndBucket(req.itemId(), req.fulfilmentNode(), InventoryBucket.onhand)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No onhand inventory for item/node"));
        if (onhand.getQuantity() < req.quantity()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Not enough onhand to allocate");
        }
        onhand.setQuantity(onhand.getQuantity() - req.quantity());
        repo.save(onhand);

        InventoryBalance allocated = repo
                .findByItemIdAndFulfilmentNodeAndBucket(req.itemId(), req.fulfilmentNode(), InventoryBucket.allocated)
                .orElseGet(() -> {
                    InventoryBalance b = new InventoryBalance();
                    b.setItemId(req.itemId());
                    b.setFulfilmentNode(req.fulfilmentNode());
                    b.setBucket(InventoryBucket.allocated);
                    b.setQuantity(0);
                    return b;
                });
        allocated.setQuantity(allocated.getQuantity() + req.quantity());
        repo.save(allocated);

        return new AllocateResult(req.itemId(), req.fulfilmentNode(), req.quantity());
    }

    public long checkInventory(String itemId, String fulfilmentNode, InventoryBucket bucket) {
        return repo
                .findByItemIdAndFulfilmentNodeAndBucket(itemId, fulfilmentNode, bucket)
                .map(InventoryBalance::getQuantity)
                .orElse(0L);
    }

    public AtpResponse getAvailableToPromise(AtpRequest req) {
        if (req.itemIds() != null && !req.itemIds().isEmpty()) {
            return atpForItems(req.itemIds());
        }
        if (req.itemId() != null && req.fulfilmentNode() != null) {
            return atpSingle(req.itemId(), req.fulfilmentNode());
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Provide either itemIds (list) or itemId + fulfilmentNode");
    }

    private AtpResponse atpSingle(String itemId, String fulfilmentNode) {
        long onhand = checkInventory(itemId, fulfilmentNode, InventoryBucket.onhand);
        long allocated = checkInventory(itemId, fulfilmentNode, InventoryBucket.allocated);
        long reserved = checkInventory(itemId, fulfilmentNode, InventoryBucket.reserved);
        long available = Math.max(0, onhand - allocated - reserved);
        LocalDate deliveryDate = LocalDate.now().plusDays(estimateLeadDays(available));
        return new AtpResponse(List.of(new AtpRow(itemId, fulfilmentNode, available, deliveryDate.toString())));
    }

    private AtpResponse atpForItems(List<String> itemIds) {
        List<String> distinct = itemIds.stream().distinct().collect(Collectors.toList());
        List<InventoryBalance> rows = repo.findByItemIdIn(distinct);
        Map<String, Set<String>> nodesByItem = new HashMap<>();
        for (InventoryBalance b : rows) {
            nodesByItem.computeIfAbsent(b.getItemId(), k -> new HashSet<>()).add(b.getFulfilmentNode());
        }
        List<AtpRow> out = new ArrayList<>();
        for (String itemId : distinct) {
            Set<String> nodes = nodesByItem.getOrDefault(itemId, Set.of("DEFAULT"));
            for (String node : nodes) {
                AtpResponse one = atpSingle(itemId, node);
                out.addAll(one.rows());
            }
        }
        return new AtpResponse(out);
    }

    private static int estimateLeadDays(long available) {
        if (available <= 0) {
            return 21;
        }
        if (available < 5) {
            return 7;
        }
        return 3;
    }

    public record AllocateResult(String itemId, String fulfilmentNode, long quantityAllocated) {}
}
