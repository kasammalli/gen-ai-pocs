package com.example.inventory.entity;

import com.example.inventory.model.InventoryBucket;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "inventory_balance")
@CompoundIndex(name = "uniq_item_node_bucket", def = "{'itemId': 1, 'fulfilmentNode': 1, 'bucket': 1}", unique = true)
public class InventoryBalance {

    @Id
    private String id;

    private String itemId;

    private String fulfilmentNode;

    private InventoryBucket bucket;

    private long quantity;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getItemId() {
        return itemId;
    }

    public void setItemId(String itemId) {
        this.itemId = itemId;
    }

    public String getFulfilmentNode() {
        return fulfilmentNode;
    }

    public void setFulfilmentNode(String fulfilmentNode) {
        this.fulfilmentNode = fulfilmentNode;
    }

    public InventoryBucket getBucket() {
        return bucket;
    }

    public void setBucket(InventoryBucket bucket) {
        this.bucket = bucket;
    }

    public long getQuantity() {
        return quantity;
    }

    public void setQuantity(long quantity) {
        this.quantity = quantity;
    }
}
