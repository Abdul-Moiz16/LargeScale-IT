package lsit.Repositories;

import java.util.List;
import java.util.UUID;

import lsit.Models.MenuItem;

public interface IMenuItemRepo {
    MenuItem create(MenuItem item);                        // generates id, starts available
    MenuItem getById(UUID restaurantId, UUID itemId);      // null if not found OR it belongs to another restaurant
    List<MenuItem> getByRestaurant(UUID restaurantId);     // all items of one restaurant
    MenuItem update(MenuItem item);                        // only price and availability may change; null if not found
}