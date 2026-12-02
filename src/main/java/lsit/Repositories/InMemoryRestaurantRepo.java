package lsit.Repositories;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import lsit.Models.Restaurant;


/**
 * In-memory implementation of IRestaurantRepo: restaurants live in a map
 * inside the app. Simple and fast for development, but data is lost on
 * restart and not shared between app copies. Replaced by S3 in Lab 4.
 */
@Repository
@ConditionalOnProperty(name = "repositories.type", havingValue = "inmemory", matchIfMissing = true)
public class InMemoryRestaurantRepo implements IRestaurantRepo {

    private final ConcurrentHashMap<UUID, Restaurant> restaurants = new ConcurrentHashMap<>();


    @Override
    public Restaurant create(Restaurant r) {
        r.id = UUID.randomUUID();
        r.open = false;
        restaurants.put(r.id, r);
        return r;
    }

    @Override
    public Restaurant getById(UUID id) {
        return restaurants.get(id);
    }

    @Override
    public List<Restaurant> getAll() {
        return List.copyOf(restaurants.values());
    }

    @Override
    public List<Restaurant> getOpen() {
        return restaurants.values().stream()
                .filter(r -> r.open)
                .toList();
    }

    @Override
    public Restaurant setOpen(UUID id, boolean open) {
        Restaurant r = restaurants.get(id);
        if (r == null) return null;
        r.open = open;
        return r;
    }
    

}
