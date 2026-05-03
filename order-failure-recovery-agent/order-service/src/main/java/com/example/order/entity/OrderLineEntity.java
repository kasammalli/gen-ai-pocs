package com.example.order.entity;

/**
 * Embedded line document inside {@link OrderEntity}.
 */
public class OrderLineEntity {

    private int lineNumber;
    private String itemId;
    private long quantity;
    private String fulfilmentNode;
    /** After successful allocation for scheduleOrder */
    private boolean lineScheduled;

    public int getLineNumber() {
        return lineNumber;
    }

    public void setLineNumber(int lineNumber) {
        this.lineNumber = lineNumber;
    }

    public String getItemId() {
        return itemId;
    }

    public void setItemId(String itemId) {
        this.itemId = itemId;
    }

    public long getQuantity() {
        return quantity;
    }

    public void setQuantity(long quantity) {
        this.quantity = quantity;
    }

    public String getFulfilmentNode() {
        return fulfilmentNode;
    }

    public void setFulfilmentNode(String fulfilmentNode) {
        this.fulfilmentNode = fulfilmentNode;
    }

    public boolean isLineScheduled() {
        return lineScheduled;
    }

    public void setLineScheduled(boolean lineScheduled) {
        this.lineScheduled = lineScheduled;
    }
}
