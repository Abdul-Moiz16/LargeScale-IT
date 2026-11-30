package lsit.Repositories;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import lsit.Exceptions.ConflictException;
import lsit.Models.Address;
import lsit.Models.Order;
import lsit.Models.OrderLine;

class InMemoryOrderRepoTest {

    private InMemoryOrderRepo repo;

    @BeforeEach
    void setUp() {
        repo = new InMemoryOrderRepo();
    }

    // helper: stores a new order and accepts it, so couriers can claim it
    private Order storedAcceptedOrder() {
        OrderLine l = new OrderLine();
        l.menuItemId = UUID.randomUUID();
        l.name = "dish";
        l.unitPriceCents = 950;
        l.quantity = 1;
        Order o = repo.create(Order.place("customer-1", UUID.randomUUID(), List.of(l), new Address()));
        repo.update(o.id, Order::accept);
        return o;
    }

    @Test
    void updateUnknownIdReturnsNull() {
        assertNull(repo.update(UUID.randomUUID(), Order::accept));
    }

    @Test
    void claimedOrderLeavesClaimableList() {
        Order o = storedAcceptedOrder();
        assertEquals(1, repo.getClaimable().size());       // before
        repo.update(o.id, x -> x.claim("courier-1"));       // action
        assertTrue(repo.getClaimable().isEmpty());          // after
    }

    @Test
    void secondClaimFails() {
        Order o = storedAcceptedOrder();
        repo.update(o.id, x -> x.claim("courier-1"));
        assertThrows(ConflictException.class, () -> repo.update(o.id, x -> x.claim("courier-2")));
        assertEquals("courier-1", repo.getById(o.id).courierId);
    }

    @Test
    void onlyOneOfManySimultaneousClaimsWins() throws InterruptedException {
        Order o = storedAcceptedOrder();
        AtomicInteger winners = new AtomicInteger();
        List<Thread> couriers = new ArrayList<>();

        for (int i = 0; i < 20; i++) {
            String courierId = "courier-" + i;
            couriers.add(Thread.ofVirtual().start(() -> {
                try {
                    repo.update(o.id, x -> x.claim(courierId));
                    winners.incrementAndGet();
                } catch (ConflictException e) {
                    // lost the race: expected for 19 of the 20
                }
            }));
        }
        for (Thread t : couriers) t.join();   // wait until all 20 are finished

        assertEquals(1, winners.get());
    }
}