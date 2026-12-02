package lsit.Repositories;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import lsit.Models.Restaurant;

// stores restaurants in s3, so they survive a restart and every app copy sees the same data
// restaurants/<id> holds the restaurant json
// index/open-restaurants/<id> is an empty marker for every open restaurant, so the open list
// only reads open restaurants instead of all of them
@Repository
@ConditionalOnProperty(name = "repositories.type", havingValue = "s3")
public class S3RestaurantRepo implements IRestaurantRepo {

    private final S3Store store;

    public S3RestaurantRepo(S3Store store) {
        this.store = store;
    }

    @Override
    public Restaurant create(Restaurant r) {
        r.id = UUID.randomUUID();
        r.open = false;
        store.put(key(r.id), r);
        return r;
    }

    @Override
    public Restaurant getById(UUID id) {
        return store.get(key(id), Restaurant.class);
    }

    @Override
    public List<Restaurant> getAll() {
        return store.list("restaurants/").stream()
                .map(name -> store.get("restaurants/" + name, Restaurant.class))
                .filter(Objects::nonNull)
                .toList();
    }

    // the markers are only hints, so we read every restaurant and check that it is really open
    // a marker left behind by a crash is skipped this way
    @Override
    public List<Restaurant> getOpen() {
        return store.list("index/open-restaurants/").stream()
                .map(name -> store.get("restaurants/" + name, Restaurant.class))
                .filter(r -> r != null && r.open)
                .toList();
    }

    // when opening we add the marker before saving the restaurant
    // when closing we save the restaurant before removing the marker
    // so if the app crashes in between, the worst case is a stale marker that getOpen skips
    @Override
    public Restaurant setOpen(UUID id, boolean open) {
        Restaurant r = getById(id);
        if (r == null) return null;
        r.open = open;
        if (open) {
            store.putMarker(openMarker(id));
            store.put(key(id), r);
        } else {
            store.put(key(id), r);
            store.delete(openMarker(id));
        }
        return r;
    }

    private static String key(UUID id) {
        return "restaurants/" + id;
    }

    private static String openMarker(UUID id) {
        return "index/open-restaurants/" + id;
    }
}
