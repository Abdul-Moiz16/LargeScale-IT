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

import lsit.Models.Restaurant;
import lsit.Repositories.InMemoryRestaurantRepo;

class RestaurantControllerTest {

    private RestaurantController controller;

    @BeforeEach
    void setUp() {
        controller = new RestaurantController(new InMemoryRestaurantRepo());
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
    void unknownIdGives404() {
        var e = assertThrows(ResponseStatusException.class,
                () -> controller.get(UUID.randomUUID()));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
    }

    @Test
    void missingNameGives400() {
        var e = assertThrows(ResponseStatusException.class,
                () -> controller.register(new Restaurant()));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
    }
}
