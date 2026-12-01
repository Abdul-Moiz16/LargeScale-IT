package lsit.Controllers;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import lsit.Exceptions.ConflictException;
import lsit.Exceptions.NotFoundException;
import lsit.Models.Address;
import lsit.Models.MenuItem;
import lsit.Models.Order;
import lsit.Models.OrderLine;
import lsit.Models.OrderStatus;
import lsit.Models.Restaurant;
import lsit.Repositories.IMenuItemRepo;
import lsit.Repositories.IRestaurantRepo;
import lsit.Repositories.InMemoryMenuItemRepo;
import lsit.Repositories.InMemoryOrderRepo;
import lsit.Repositories.InMemoryRestaurantRepo;

class OrderControllerTest {

    private OrderController controller;
    private IRestaurantRepo restaurants;
    private IMenuItemRepo menu;
    private InMemoryOrderRepo orders;
    private UUID restaurantId;
    private UUID itemId;

    // fresh repos with one open restaurant (owned by "user-1") and one menu item (Margherita, 9.50);
    // the controller acts as "user-1", who plays all three roles, like our own GitLab accounts
    @BeforeEach
    void setUp() {
        restaurants = new InMemoryRestaurantRepo();
        menu = new InMemoryMenuItemRepo();
        orders = new InMemoryOrderRepo();
        controller = new OrderController(orders, restaurants, menu, () -> "user-1");

        Restaurant r = new Restaurant();
        r.name = "Pizza Roma";
        r.ownerId = "user-1";
        restaurantId = restaurants.create(r).id;
        restaurants.setOpen(restaurantId, true);

        MenuItem pizza = new MenuItem();
        pizza.restaurantId = restaurantId;
        pizza.name = "Margherita";
        pizza.priceCents = 950;
        itemId = menu.create(pizza).id;
    }

    // helper: places an order through the controller, like a customer sending the JSON body
    private Order place(int quantity, long priceTheClientClaims) {
        OrderLine line = new OrderLine();
        line.menuItemId = itemId;
        line.quantity = quantity;
        line.unitPriceCents = priceTheClientClaims;
        Order request = new Order();
        request.restaurantId = restaurantId;
        request.deliveryAddress = new Address();
        request.lines = List.of(line);
        return controller.place(request);
    }

    // helper: a second controller on the same repos, acting as a different logged-in user
    private OrderController asUser(String userId) {
        return new OrderController(orders, restaurants, menu, () -> userId);
    }

    @Test
    void otherRestaurantCannotAcceptMyOrder() {
        Order o = place(1, 950);
        assertThrows(NotFoundException.class, () -> asUser("someone-else").accept(o.id));
    }

    @Test
    void otherCustomerCannotSeeMyOrder() {
        Order o = place(1, 950);
        assertThrows(NotFoundException.class, () -> asUser("someone-else").myOrder(o.id));
        assertTrue(asUser("someone-else").myOrders().isEmpty());
    }

    @Test
    void otherCourierCannotDeliverMyClaimedOrder() {
        Order o = place(1, 950);
        controller.accept(o.id);
        controller.claim(o.id);          // user-1 is the courier now
        controller.ready(o.id);
        assertThrows(NotFoundException.class, () -> asUser("someone-else").pickUp(o.id));
    }

    @Test
    void fullProcessEndsDelivered() {
        Order o = place(2, 950);
        controller.accept(o.id);
        controller.claim(o.id);
        controller.ready(o.id);
        controller.pickUp(o.id);
        Order done = controller.deliver(o.id);

        assertEquals(OrderStatus.DELIVERED, done.status);
        assertNotNull(done.deliveredAt);
    }

    @Test
    void priceComesFromMenuNotFromClient() {
        Order o = place(2, 1);                  // client tries to pay 1 cent per pizza
        assertEquals(1900, o.totalCents);       // server used the menu price: 2 x 950
    }

    @Test
    void closedRestaurantGivesConflict() {
        restaurants.setOpen(restaurantId, false);
        assertThrows(ConflictException.class, () -> place(1, 950));
    }

    @Test
    void zeroQuantityGives400() {
        var e = assertThrows(ResponseStatusException.class, () -> place(0, 950));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
    }

    @Test
    void cannotCancelAfterAccept() {
        Order o = place(1, 950);
        controller.accept(o.id);
        assertThrows(ConflictException.class, () -> controller.cancel(o.id));
    }

    @Test
    void cannotPickUpBeforeReady() {
        Order o = place(1, 950);
        controller.accept(o.id);
        controller.claim(o.id);
        assertThrows(ConflictException.class, () -> controller.pickUp(o.id));
    }

    @Test
    void claimedOrderLeavesClaimableList() {
        Order o = place(1, 950);
        controller.accept(o.id);
        assertEquals(1, controller.claimable().size());   // before
        controller.claim(o.id);                           // action
        assertTrue(controller.claimable().isEmpty());     // after
    }
}