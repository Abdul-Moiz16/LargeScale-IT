package lsit.Controllers;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import lsit.Exceptions.NotFoundException;
import lsit.Models.MenuItem;
import lsit.Models.Restaurant;
import lsit.Repositories.InMemoryMenuItemRepo;
import lsit.Repositories.InMemoryRestaurantRepo;

class RestaurantControllerTest {

    private RestaurantController controller;
    private InMemoryRestaurantRepo restaurants;
    private InMemoryMenuItemRepo menu;

    // fresh repos and a controller acting as user "owner-1" before each test
    @BeforeEach
    void setUp() {
        restaurants = new InMemoryRestaurantRepo();
        menu = new InMemoryMenuItemRepo();
        controller = new RestaurantController(restaurants, menu, () -> "owner-1");
    }

    @Test
    void registeringUserBecomesOwner() {
        Restaurant r = new Restaurant();
        r.name = "Pizza Roma";
        r.ownerId = "someone-else";          // client tries to cheat

        Restaurant saved = controller.register(r);

        assertEquals("owner-1", saved.ownerId);
    }

    @Test
    void otherUserCannotOpenMyRestaurant() {
        Restaurant r = new Restaurant();
        r.name = "Pizza Roma";
        Restaurant saved = controller.register(r);

        RestaurantController stranger = new RestaurantController(restaurants, menu, () -> "someone-else");

        assertThrows(NotFoundException.class, () -> stranger.open(saved.id));
        assertFalse(restaurants.getById(saved.id).open);   // still closed
    }

    @Test
    void newRestaurantGetsIdAndStartsClosed() {
        Restaurant r = new Restaurant();
        r.name = "Pizza Roma";
        r.open = true;                       // client tries to cheat

        Restaurant saved = controller.register(r);

        assertNotNull(saved.id);
        assertFalse(saved.open);
    }

    @Test
    void openRestaurantAppearsInOpenList() {
        Restaurant r = new Restaurant();
        r.name = "Pizza Roma";
        Restaurant saved = controller.register(r);

        assertTrue(controller.list(true).isEmpty());   // before
        controller.open(saved.id);                     // action
        assertEquals(1, controller.list(true).size()); // after
    }

    @Test
    void unknownIdThrowsNotFound() {
        assertThrows(NotFoundException.class, () -> controller.get(UUID.randomUUID()));
    }
    
    @Test
    void missingNameGives400() {
        var e = assertThrows(ResponseStatusException.class,
                () -> controller.register(new Restaurant()));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
    }

    @Test
    void soldOutItemDisappearsFromMenu() {
        Restaurant r = new Restaurant();
        r.name = "Pizza Roma";
        Restaurant saved = controller.register(r);

        MenuItem pizza = new MenuItem();
        pizza.name = "Margherita";
        pizza.priceCents = 950;
        MenuItem added = controller.addMenuItem(saved.id, pizza);

        assertEquals(1, controller.getMenu(saved.id).size());     // before

        MenuItem soldOut = new MenuItem();
        soldOut.priceCents = 950;
        soldOut.available = false;
        controller.updateMenuItem(saved.id, added.id, soldOut);   // action

        assertTrue(controller.getMenu(saved.id).isEmpty());       // after
    }
}
