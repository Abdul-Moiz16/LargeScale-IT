package lsit.Models;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;

import lsit.Exceptions.ConflictException;

class OrderTest {

    @Test
    void placeComputesTotalAndStartsPlaced() {
        Order o = newOrder();
        assertEquals(2200, o.totalCents);
        assertEquals(OrderStatus.PLACED, o.status);
        assertNotNull(o.placedAt);
    }

    @Test
    void happyPathEndsDelivered() {
        Order o = newOrder();
        o.accept();
        o.markReady();
        o.claim("courier-1");
        o.pickUp();
        o.deliver();
        assertEquals(OrderStatus.DELIVERED, o.status);
        assertNotNull(o.deliveredAt);
    }

    @Test
    void cannotCancelAfterAccept() {
        Order o = newOrder();
        o.accept();
        assertThrows(ConflictException.class, o::cancel);
        assertEquals(OrderStatus.ACCEPTED, o.status);   // failed change left it untouched
    }

    @Test
    void claimOnlyOnce() {
        Order o = newOrder();
        o.accept();
        o.claim("courier-1");
        assertThrows(ConflictException.class, () -> o.claim("courier-2"));
        assertEquals("courier-1", o.courierId);
    }

    @Test
    void cannotPickUpWithoutCourier() {
        Order o = newOrder();
        o.accept();
        o.markReady();
        assertThrows(ConflictException.class, o::pickUp);
    }

    // helper: one order line with the given price (cents) and quantity
    private static OrderLine line(long priceCents, int quantity) {
        OrderLine l = new OrderLine();
        l.menuItemId = UUID.randomUUID();
        l.name = "dish";
        l.unitPriceCents = priceCents;
        l.quantity = quantity;
        return l;
    }

    // helper: a fresh PLACED order via Order.place, total 2 x 9.50 + 1 x 3.00 = 22.00
    private static Order newOrder() {
        return Order.place("customer-1", UUID.randomUUID(),
                List.of(line(950, 2), line(300, 1)), new Address());
    }
}