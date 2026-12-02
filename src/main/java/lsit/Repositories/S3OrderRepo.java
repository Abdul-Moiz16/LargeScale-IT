package lsit.Repositories;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import lsit.Exceptions.ConflictException;
import lsit.Models.Order;
import lsit.Models.OrderStatus;

// stores orders in s3
// orders/<order id> holds the order json, this is the truth about an order
// s3 can not search inside objects, it can only list keys under a folder
// so for every list we need there is a folder of empty marker objects
// index/customer-orders/<hashed customer id>/<order id> for my orders
// index/restaurant-active/<restaurant id>/<order id> for the orders a restaurant still works on
// index/claimable/<order id> for the orders a courier may claim
// markers are only hints, a reader always reads the order itself and checks it again
@Repository
@ConditionalOnProperty(name = "repositories.type", havingValue = "s3")
public class S3OrderRepo implements IOrderRepo {

    private static final Set<OrderStatus> ACTIVE =
            Set.of(OrderStatus.PLACED, OrderStatus.ACCEPTED, OrderStatus.READY_FOR_PICKUP);

    // how often update tries again when another write got in between
    // after that many lost races we give up and the client gets 409
    private static final int MAX_TRIES = 5;

    private final S3Store store;

    public S3OrderRepo(S3Store store) {
        this.store = store;
    }

    // markers go in before the order is written, so a new order is never missing from a list
    // if no one else used this key yet the write succeeds, a random id makes a clash practically impossible
    @Override
    public Order create(Order o) {
        o.id = UUID.randomUUID();
        for (String marker : markersFor(o)) {
            store.putMarker(marker);
        }
        if (!store.putIfAbsent(key(o.id), o)) {
            throw new ConflictException("order " + o.id + " already exists");
        }
        return o;
    }

    @Override
    public Order getById(UUID id) {
        return store.get(key(id), Order.class);
    }

    @Override
    public List<Order> getByCustomer(String customerId) {
        return ordersIn("index/customer-orders/" + S3Store.hash(customerId) + "/").stream()
                .filter(o -> customerId.equals(o.customerId))
                .toList();
    }

    @Override
    public List<Order> getActiveByRestaurant(UUID restaurantId) {
        return ordersIn("index/restaurant-active/" + restaurantId + "/").stream()
                .filter(o -> restaurantId.equals(o.restaurantId))
                .filter(o -> ACTIVE.contains(o.status))
                .toList();
    }

    @Override
    public List<Order> getClaimable() {
        return ordersIn("index/claimable/").stream()
                .filter(Order::claimable)
                .toList();
    }

    // reads the order with its etag, applies the change and writes it back only if the etag is still the same
    // if another app copy changed the order in between, s3 refuses the write and we start again with the new order
    // when the change is no longer allowed, for example the order is already claimed,
    // the order method throws a conflict exception and the client gets 409
    // returns null if the order does not exist
    @Override
    public Order update(UUID id, Consumer<Order> change) {
        for (int i = 0; i < MAX_TRIES; i++) {
            S3Store.Stored<Order> stored = store.read(key(id), Order.class);
            if (stored == null) return null;

            Order o = stored.value();
            Set<String> before = markersFor(o);
            change.accept(o);
            Set<String> after = markersFor(o);

            // new markers go in before the write
            for (String marker : after) {
                if (!before.contains(marker)) store.putMarker(marker);
            }
            if (store.putIfMatch(key(id), o, stored.etag())) {
                // old markers are removed only after the write worked
                for (String marker : before) {
                    if (!after.contains(marker)) store.delete(marker);
                }
                return o;
            }
            // lost the race, a marker we just added may be stale now but readers skip those
        }
        throw new ConflictException("order " + id + " is being changed by someone else, try again");
    }

    // the markers an order should have in its current state
    private static Set<String> markersFor(Order o) {
        Set<String> markers = new HashSet<>();
        markers.add("index/customer-orders/" + S3Store.hash(o.customerId) + "/" + o.id);
        if (ACTIVE.contains(o.status)) {
            markers.add("index/restaurant-active/" + o.restaurantId + "/" + o.id);
        }
        if (o.claimable()) {
            markers.add("index/claimable/" + o.id);
        }
        return markers;
    }

    // reads every order that has a marker in the folder
    // a marker whose order is gone is skipped
    // we do not delete stale markers here, because the marker may belong to a write that is still running
    private List<Order> ordersIn(String folder) {
        return store.list(folder).stream()
                .map(name -> store.get(key(UUID.fromString(name)), Order.class))
                .filter(o -> o != null)
                .toList();
    }

    private static String key(UUID id) {
        return "orders/" + id;
    }
}
