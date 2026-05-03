package com.example.inventory.repo;

import com.example.inventory.entity.InventoryBalance;
import com.example.inventory.model.InventoryBucket;
import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface InventoryBalanceRepository extends MongoRepository<InventoryBalance, String> {

    List<InventoryBalance> findByItemId(String itemId);

    List<InventoryBalance> findByItemIdIn(List<String> itemIds);

    Optional<InventoryBalance> findByItemIdAndFulfilmentNodeAndBucket(
            String itemId, String fulfilmentNode, InventoryBucket bucket);
}
