package io.forgecart.orders;

import io.forgecart.catalog.ProductRepository;
import io.forgecart.common.error.BusinessConflictException;
import io.forgecart.config.OrderMetrics;
import io.forgecart.inventory.InventoryMovementRepository;
import io.forgecart.inventory.InventoryRepository;
import io.forgecart.outbox.OutboxService;
import io.forgecart.security.user.UserAccount;
import io.forgecart.security.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceIdempotencyTest {

    @Mock private OrderRepository orderRepository;
    @Mock private UserRepository userRepository;
    @Mock private ProductRepository productRepository;
    @Mock private InventoryRepository inventoryRepository;
    @Mock private InventoryMovementRepository movementRepository;
    @Mock private OutboxService outboxService;
    @Mock private OrderMetrics orderMetrics;

    private OrderService orderService;
    private UUID customerId;
    private UserAccount customer;
    private CustomerOrder existingOrder;

    @BeforeEach
    void setUp() {
        orderService = new OrderService(orderRepository, userRepository, productRepository,
                inventoryRepository, movementRepository, outboxService, orderMetrics);
        customerId = UUID.randomUUID();
        customer = mock(UserAccount.class);
        when(customer.getId()).thenReturn(customerId);
        existingOrder = mock(CustomerOrder.class);
        when(existingOrder.getId()).thenReturn(UUID.randomUUID());
        when(existingOrder.getCustomer()).thenReturn(customer);
        when(existingOrder.getStatus()).thenReturn(OrderStatus.PLACED);
        when(existingOrder.getTotal()).thenReturn(new BigDecimal("25.00"));
        when(existingOrder.getCurrency()).thenReturn("EUR");
        when(existingOrder.getItems()).thenReturn(List.of());
        when(existingOrder.getCreatedAt()).thenReturn(Instant.parse("2026-12-19T12:00:00Z"));
        when(existingOrder.getUpdatedAt()).thenReturn(Instant.parse("2026-12-19T12:00:00Z"));
        when(existingOrder.getVersion()).thenReturn(0L);
    }

    @Test
    void retryWithSameKeyAndSameCartReturnsExistingOrderWithoutTouchingInventory() {
        CreateOrderRequest request = request(1);
        when(userRepository.findByIdForUpdate(customerId)).thenReturn(Optional.of(customer));
        when(orderRepository.findByCustomerIdAndIdempotencyKey(customerId, "checkout-abc"))
                .thenReturn(Optional.of(existingOrder));
        when(existingOrder.getRequestFingerprint()).thenReturn(CartFingerprint.of(request));

        OrderResponse response = orderService.placeOrder(customerId, "checkout-abc", request);

        assertThat(response.id()).isEqualTo(existingOrder.getId());
        assertThat(response.status()).isEqualTo(OrderStatus.PLACED);
        verify(productRepository, never()).findById(org.mockito.ArgumentMatchers.any());
        verify(inventoryRepository, never()).findByProductIdForUpdate(org.mockito.ArgumentMatchers.any());
        verify(outboxService, never()).record(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void retryWithSameKeyAndDifferentCartIsRejected() {
        CreateOrderRequest request = request(2);
        when(userRepository.findByIdForUpdate(customerId)).thenReturn(Optional.of(customer));
        when(orderRepository.findByCustomerIdAndIdempotencyKey(customerId, "checkout-abc"))
                .thenReturn(Optional.of(existingOrder));
        when(existingOrder.getRequestFingerprint()).thenReturn(CartFingerprint.of(request(1)));

        assertThatThrownBy(() -> orderService.placeOrder(customerId, "checkout-abc", request))
                .isInstanceOf(BusinessConflictException.class)
                .hasMessageContaining("different request body");
    }

    @Test
    void cartFingerprintDoesNotDependOnLineOrder() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        CreateOrderRequest left = new CreateOrderRequest(List.of(
                new CreateOrderLineRequest(first, 1), new CreateOrderLineRequest(second, 3)));
        CreateOrderRequest right = new CreateOrderRequest(List.of(
                new CreateOrderLineRequest(second, 3), new CreateOrderLineRequest(first, 1)));

        assertThat(CartFingerprint.of(left)).isEqualTo(CartFingerprint.of(right));
    }

    private CreateOrderRequest request(int quantity) {
        return new CreateOrderRequest(List.of(new CreateOrderLineRequest(UUID.fromString(
                "11111111-1111-1111-1111-111111111111"), quantity)));
    }
}
