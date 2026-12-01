package com.nearbite.order;

import com.nearbite.common.model.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "order_items")
public class OrderItem extends BaseEntity {

    @Column(name = "order_id", nullable = false)
    private UUID orderId;

    @Column(name = "menu_item_id")
    private UUID menuItemId;

    @Column(name = "name_snapshot", nullable = false, length = 160)
    private String nameSnapshot;

    @Column(name = "unit_price_paise_snapshot", nullable = false)
    private int unitPricePaiseSnapshot;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "line_total_paise", nullable = false)
    private int lineTotalPaise;

    public UUID getOrderId() {
        return orderId;
    }

    public void setOrderId(UUID orderId) {
        this.orderId = orderId;
    }

    public UUID getMenuItemId() {
        return menuItemId;
    }

    public void setMenuItemId(UUID menuItemId) {
        this.menuItemId = menuItemId;
    }

    public String getNameSnapshot() {
        return nameSnapshot;
    }

    public void setNameSnapshot(String nameSnapshot) {
        this.nameSnapshot = nameSnapshot;
    }

    public int getUnitPricePaiseSnapshot() {
        return unitPricePaiseSnapshot;
    }

    public void setUnitPricePaiseSnapshot(int unitPricePaiseSnapshot) {
        this.unitPricePaiseSnapshot = unitPricePaiseSnapshot;
    }

    public int getQuantity() {
        return quantity;
    }

    public void setQuantity(int quantity) {
        this.quantity = quantity;
    }

    public int getLineTotalPaise() {
        return lineTotalPaise;
    }

    public void setLineTotalPaise(int lineTotalPaise) {
        this.lineTotalPaise = lineTotalPaise;
    }
}
