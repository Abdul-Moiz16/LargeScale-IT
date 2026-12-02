package lsit.Repositories;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import lsit.Models.Order;
import lsit.Models.OrderStatus;

/**
 * In-memory implementation of IOrderRepo orders live in a map inside the app.
 * update() runs each change inside computeIfPresent, so two changes to the same
 * order (e.g. two couriers claiming) happen one after the other, never at once.
 * Data is lost on restart; replaced by S3 in Lab 4.
 */
@Repository
@ConditionalOnProperty(name = "repositories.type", havingValue = "inmemory", matchIfMissing = true)
public class InMemoryOrderRepo implements IOrderRepo {

    private static final Set<OrderStatus> ACTIVE =
            Set.of(OrderStatus.PLACED, OrderStatus.ACCEPTED, OrderStatus.READY_FOR_PICKUP);

    private final ConcurrentHashMap<UUID, Order> orders = new ConcurrentHashMap<>();

    @Override
    public Order create(Order o) {
        o.id = UUID.randomUUID();
        orders.put(o.id, o);
        return o;
    }

    @Override
    public Order getById(UUID id) {
        return orders.get(id);
    }

    @Override
    public List<Order> getByCustomer(String customerId) {
        return orders.values().stream()
                .filter(o -> o.customerId.equals(customerId))
                .toList();
    }

    @Override
    public List<Order> getActiveByRestaurant(UUID restaurantId) {
        return orders.values().stream()
                .filter(o -> o.restaurantId.equals(restaurantId))
                .filter(o -> ACTIVE.contains(o.status))
                .toList();
    }

    @Override
    public List<Order> getClaimable() {
        return orders.values().stream()
                .filter(Order::claimable)
                .toList();
    }

    // runs the change (e.g. o -> o.claim(courierId)) while holding this one order, so two
    // changes to the same order never run at once; returns null if the id doesn't exist
    @Override
    public Order update(UUID id, Consumer<Order> change) {
        return orders.computeIfPresent(id, (key, o) -> {
            change.accept(o);
            return o;
        });
    }
}