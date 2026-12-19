package io.forgecart.orders;

import io.forgecart.common.error.BusinessConflictException;
import io.forgecart.security.user.Role;
import io.forgecart.security.user.UserAccount;
import io.forgecart.catalog.Product;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderLifecycleTest {

    @Test
    void followsTheSupportedOrderLifecycle() {
        CustomerOrder order = order();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PLACED);

        order.transitionTo(OrderStatus.CONFIRMED);
        order.transitionTo(OrderStatus.PROCESSING);
        order.transitionTo(OrderStatus.SHIPPED);
        order.transitionTo(OrderStatus.DELIVERED);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.DELIVERED);
        assertThatThrownBy(() -> order.transitionTo(OrderStatus.CANCELLED))
                .isInstanceOf(BusinessConflictException.class)
                .hasMessageContaining("cannot transition");
    }

    @Test
    void allowsCancellationBeforeFulfilment() {
        CustomerOrder order = order();
        order.transitionTo(OrderStatus.CONFIRMED);
        order.transitionTo(OrderStatus.CANCELLED);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    private CustomerOrder order() {
        UserAccount customer = new UserAccount("customer@example.com", "hash", "Test Customer", Role.CUSTOMER);
        Product product = new Product("SKU-1", "Demo product", "Test", new BigDecimal("12.50"), "USD");
        return new CustomerOrder(customer, "checkout-1", "fingerprint", "USD", List.of(new OrderItem(product, 2)));
    }
}
