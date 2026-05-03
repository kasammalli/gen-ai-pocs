package com.example.inventory.config;

import com.example.inventory.model.InventoryBucket;
import com.example.inventory.repo.InventoryBalanceRepository;
import com.example.inventory.entity.InventoryBalance;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class DemoInventoryLoader {

    @Bean
    CommandLineRunner seedDemoInventory(InventoryBalanceRepository repo) {
        return args -> {
            if (repo.count() > 0) {
                return;
            }
            upsert(repo, "SKU-1", "EAST-DC", InventoryBucket.onhand, 100);
            upsert(repo, "SKU-1", "WEST-DC", InventoryBucket.onhand, 2);
            upsert(repo, "SKU-2", "EAST-DC", InventoryBucket.onhand, 50);
        };
    }

    private static void upsert(
            InventoryBalanceRepository repo, String item, String node, InventoryBucket bucket, long qty) {
        InventoryBalance b =
                repo.findByItemIdAndFulfilmentNodeAndBucket(item, node, bucket).orElseGet(InventoryBalance::new);
        b.setItemId(item);
        b.setFulfilmentNode(node);
        b.setBucket(bucket);
        b.setQuantity(qty);
        repo.save(b);
    }
}
