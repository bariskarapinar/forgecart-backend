package io.forgecart.catalog;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductDomainTest {

    @Test
    void normalizesSkuAndCurrency() {
        Product product = new Product("  sku-100  ", "Mechanical Keyboard", "A keyboard",
                new BigDecimal("129.90"), "usd");

        assertThat(product.getSku()).isEqualTo("SKU-100");
        assertThat(product.getCurrency()).isEqualTo("USD");
        assertThat(product.getStatus()).isEqualTo(ProductStatus.ACTIVE);
    }

    @Test
    void deactivatedProductCanBeActivatedAgain() {
        Product product = product();
        product.deactivate();
        assertThat(product.getStatus()).isEqualTo(ProductStatus.INACTIVE);
        product.activate();
        assertThat(product.getStatus()).isEqualTo(ProductStatus.ACTIVE);
    }

    @Test
    void rejectsNonPositivePrice() {
        assertThatThrownBy(() -> product().updateDetails("Keyboard", "", BigDecimal.ZERO, "USD"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("greater than zero");
    }

    private Product product() {
        return new Product("KB-001", "Keyboard", "Mechanical keyboard", new BigDecimal("99.90"), "USD");
    }
}
