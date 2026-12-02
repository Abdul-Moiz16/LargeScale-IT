package lsit.Repositories;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import lsit.Models.MenuItem;

// stores menu items in s3 under menu-items/<restaurant id>/<item id>
// the restaurant id is part of the key, so the menu of one restaurant is one folder to list
// and an item of another restaurant is simply not found
@Repository
@ConditionalOnProperty(name = "repositories.type", havingValue = "s3")
public class S3MenuItemRepo implements IMenuItemRepo {

    private final S3Store store;

    public S3MenuItemRepo(S3Store store) {
        this.store = store;
    }

    @Override
    public MenuItem create(MenuItem item) {
        item.id = UUID.randomUUID();
        item.available = true;
        store.put(key(item.restaurantId, item.id), item);
        return item;
    }

    @Override
    public MenuItem getById(UUID restaurantId, UUID itemId) {
        return store.get(key(restaurantId, itemId), MenuItem.class);
    }

    @Override
    public List<MenuItem> getByRestaurant(UUID restaurantId) {
        return store.list(folder(restaurantId)).stream()
                .map(name -> store.get(folder(restaurantId) + name, MenuItem.class))
                .filter(Objects::nonNull)
                .toList();
    }

    // only price and availability may change, every other field keeps its stored value
    @Override
    public MenuItem update(MenuItem item) {
        MenuItem existing = getById(item.restaurantId, item.id);
        if (existing == null) return null;
        existing.priceCents = item.priceCents;
        existing.available = item.available;
        store.put(key(existing.restaurantId, existing.id), existing);
        return existing;
    }

    private static String folder(UUID restaurantId) {
        return "menu-items/" + restaurantId + "/";
    }

    private static String key(UUID restaurantId, UUID itemId) {
        return folder(restaurantId) + itemId;
    }
}
