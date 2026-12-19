package io.forgecart.inventory;

import io.forgecart.catalog.Product;
import io.forgecart.common.error.BusinessConflictException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InventoryItemTest {

    @Test
    void appliesStockMovementsWithoutAllowingNegativeStock() {
        Product product = new Product("SKU-7", "Monitor", "27 inch monitor", new BigDecimal("249.00"), "USD");
        InventoryItem inventory = new InventoryItem(product, 10);

        inventory.changeQuantity(-4);
        inventory.changeQuantity(2);

        assertThat(inventory.getQuantityOnHand()).isEqualTo(8);
        assertThatThrownBy(() -> inventory.changeQuantity(-9))
                .isInstanceOf(BusinessConflictException.class)
                .hasMessageContaining("Insufficient stock");
        assertThat(inventory.getQuantityOnHand()).isEqualTo(8);
    }
}
