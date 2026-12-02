package lsit.Repositories;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import lsit.Models.MenuItem;

/**
 * In-memory implementation of IMenuItemRepo: menu items live in a map
 * (item id to item) inside the app. Simple and fast for development, but data
 * is lost on restart and not shared between app copies. Replaced by S3 in Lab 4.
 */
@Repository
@ConditionalOnProperty(name = "repositories.type", havingValue = "inmemory", matchIfMissing = true)
public class InMemoryMenuItemRepo implements IMenuItemRepo {

    private final ConcurrentHashMap<UUID, MenuItem> items = new ConcurrentHashMap<>();

    @Override
    public MenuItem create(MenuItem item) {
        item.id = UUID.randomUUID();
        item.available = true;
        items.put(item.id, item);
        return item;
    }

    @Override
    public MenuItem getById(UUID restaurantId, UUID itemId) {
        MenuItem item = items.get(itemId);
        if (item == null || !item.restaurantId.equals(restaurantId)) return null;
        return item;
    }

    @Override
    public List<MenuItem> getByRestaurant(UUID restaurantId) {
        return items.values().stream()
                .filter(i -> i.restaurantId.equals(restaurantId))
                .toList();
    }

    @Override
    public MenuItem update(MenuItem item) {
        MenuItem existing = getById(item.restaurantId, item.id);
        if (existing == null) return null;
        existing.priceCents = item.priceCents;
        existing.available = item.available;
        return existing;
    }
}