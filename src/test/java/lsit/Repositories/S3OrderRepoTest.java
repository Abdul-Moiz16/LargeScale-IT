package lsit.Repositories;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import lsit.Exceptions.ConflictException;
import lsit.Models.Address;
import lsit.Models.Order;
import lsit.Models.OrderLine;
import lsit.Models.OrderStatus;

// same checks as InMemoryOrderRepoTest, but against the s3 repo with a fake s3 in memory
// it also checks the index markers, because those only exist in the s3 version
class S3OrderRepoTest {

    private FakeS3Client s3;
    private S3OrderRepo repo;

    @BeforeEach
    void setUp() {
        s3 = new FakeS3Client();
        repo = new S3OrderRepo(new S3Store(s3, "test-bucket", "food/"));
    }

    // helper: stores a new order of customer-1 and accepts it, so couriers can claim it
    private Order storedAcceptedOrder() {
        Order o = storedPlacedOrder();
        repo.update(o.id, Order::accept);
        return o;
    }

    private Order storedPlacedOrder() {
        OrderLine l = new OrderLine();
        l.menuItemId = UUID.randomUUID();
        l.name = "dish";
        l.unitPriceCents = 950;
        l.quantity = 1;
        return repo.create(Order.place("customer-1", UUID.randomUUID(), List.of(l), new Address()));
    }

    private boolean hasKeyEndingWith(String folder, UUID orderId) {
        return s3.keys().stream().anyMatch(k -> k.startsWith("food/index/" + folder) && k.endsWith("/" + orderId));
    }

    private boolean isClaimableMarker(UUID orderId) {
        return s3.keys().contains("food/index/claimable/" + orderId);
    }

    @Test
    void storedOrderComesBackTheSame() {
        Order o = storedPlacedOrder();
        Order read = repo.getById(o.id);
        assertEquals(o.totalCents, read.totalCents);
        assertEquals(OrderStatus.PLACED, read.status);
        assertEquals(o.placedAt, read.placedAt);
        assertEquals("dish", read.lines.get(0).name);
    }

    @Test
    void updateUnknownIdReturnsNull() {
        assertNull(repo.update(UUID.randomUUID(), Order::accept));
    }

    @Test
    void placedOrderShowsUpForCustomerAndRestaurant() {
        Order o = storedPlacedOrder();
        assertEquals(1, repo.getByCustomer("customer-1").size());
        assertTrue(repo.getByCustomer("customer-2").isEmpty());
        assertEquals(1, repo.getActiveByRestaurant(o.restaurantId).size());
        assertTrue(repo.getClaimable().isEmpty());
    }

    @Test
    void customerIdIsHashedInTheKey() {
        storedPlacedOrder();
        assertFalse(s3.keys().stream().anyMatch(k -> k.contains("customer-1")));
    }

    @Test
    void claimedOrderLeavesClaimableList() {
        Order o = storedAcceptedOrder();
        assertEquals(1, repo.getClaimable().size());       // before
        assertTrue(isClaimableMarker(o.id));
        repo.update(o.id, x -> x.claim("courier-1"));       // action
        assertTrue(repo.getClaimable().isEmpty());          // after
        assertFalse(isClaimableMarker(o.id));
    }

    @Test
    void pickedUpOrderLeavesRestaurantList() {
        Order o = storedAcceptedOrder();
        repo.update(o.id, x -> x.claim("courier-1"));
        repo.update(o.id, Order::markReady);
        repo.update(o.id, Order::pickUp);
        assertTrue(repo.getActiveByRestaurant(o.restaurantId).isEmpty());
        assertFalse(hasKeyEndingWith("restaurant-active/", o.id));
        assertTrue(hasKeyEndingWith("customer-orders/", o.id));   // the customer still sees it
    }

    @Test
    void secondClaimFails() {
        Order o = storedAcceptedOrder();
        repo.update(o.id, x -> x.claim("courier-1"));
        assertThrows(ConflictException.class, () -> repo.update(o.id, x -> x.claim("courier-2")));
        assertEquals("courier-1", repo.getById(o.id).courierId);
    }

    @Test
    void staleMarkerIsSkipped() {
        // a marker without an order, like after a crash between writing the marker and the order
        new S3Store(s3, "test-bucket", "food/").putMarker("index/claimable/" + UUID.randomUUID());
        assertTrue(repo.getClaimable().isEmpty());
    }

    @Test
    void secondAppCopySeesTheSameOrders() {
        Order o = storedAcceptedOrder();
        // a second repo on the same bucket, like a second copy of the app or the app after a restart
        S3OrderRepo otherCopy = new S3OrderRepo(new S3Store(s3, "test-bucket", "food/"));
        otherCopy.update(o.id, x -> x.claim("courier-1"));
        assertEquals("courier-1", repo.getById(o.id).courierId);
        assertThrows(ConflictException.class, () -> repo.update(o.id, x -> x.claim("courier-2")));
    }

    @Test
    void onlyOneOfManySimultaneousClaimsWins() throws InterruptedException {
        Order o = storedAcceptedOrder();
        AtomicInteger winners = new AtomicInteger();
        List<Thread> couriers = new ArrayList<>();

        for (int i = 0; i < 20; i++) {
            String courierId = "courier-" + i;
            // every courier gets its own repo, like 20 app copies sharing one bucket
            S3OrderRepo copy = new S3OrderRepo(new S3Store(s3, "test-bucket", "food/"));
            couriers.add(Thread.ofVirtual().start(() -> {
                try {
                    copy.update(o.id, x -> x.claim(courierId));
                    winners.incrementAndGet();
                } catch (ConflictException e) {
                    // lost the race: expected for 19 of the 20
                }
            }));
        }
        for (Thread t : couriers) t.join();   // wait until all 20 are finished

        assertEquals(1, winners.get());
        assertFalse(isClaimableMarker(o.id));
    }
}
