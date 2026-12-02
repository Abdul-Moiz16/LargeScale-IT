package lsit.Controllers;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.annotation.JsonView;

import lsit.Exceptions.NotFoundException;
import lsit.Models.MenuItem;
import lsit.Models.Restaurant;
import lsit.Models.Views;
import lsit.Repositories.IMenuItemRepo;
import lsit.Repositories.IRestaurantRepo;
import lsit.Roles;

@RestController  // spring send web req to this class and return values are turned into JSON automatically
public class RestaurantController {

    private final IRestaurantRepo restaurants;
    private final IMenuItemRepo menu;
    private final CurrentUser me;
    
    public RestaurantController(IRestaurantRepo restaurants, IMenuItemRepo menu, CurrentUser me) {
        this.restaurants = restaurants;
        this.menu = menu;
        this.me = me;
    }

    @JsonView(Views.Everyone.class)
    @Roles.Restaurant
    @PostMapping("/restaurants") // post means create new resource, in this case a restaurant and requestbody spring turns the JSON sent by client into res object
    public Restaurant register(@RequestBody Restaurant r) {
        if (r.name == null || r.name.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Restaurant name is required");
        }
        r.ownerId = me.id();    // the caller owns the restaurant; never taken from the request body
        return restaurants.create(r);
    }
    
    @JsonView(Views.Everyone.class)
    @Roles.Restaurant
    @PostMapping("/restaurants/{id}/open")              // id in the path and PathVariable means spring takes id from url
    public Restaurant open(@PathVariable UUID id) {
        ownRestaurant(id);  // throws 404 if the restaurant doesn't exist or the caller doesn't own it
        return restaurants.setOpen(id, true);
    }
    
    @JsonView(Views.Everyone.class)
    @Roles.Restaurant
    @PostMapping("/restaurants/{id}/close")
    public Restaurant close(@PathVariable UUID id) {
        ownRestaurant(id);  // throws 404 if the restaurant doesn't exist or the caller doesn't own it
        return restaurants.setOpen(id, false);
    }
    
    @JsonView(Views.Everyone.class)
    @Roles.Customer
    @GetMapping("/restaurants")         
    public List<Restaurant> list(@RequestParam(defaultValue = "false") boolean open) {          // requestparam reads ?open=true from the url witout it default is false
        // the open list comes straight from the repo, so on s3 it only reads the open restaurants
        return open ? restaurants.getOpen() : restaurants.getAll();
    }
    
    @JsonView(Views.Everyone.class)
    @GetMapping("/restaurants/{id}")
    public Restaurant get(@PathVariable UUID id) {
        return orNotFound(restaurants.getById(id));
    }

    // adding menu item
    @JsonView(Views.Everyone.class)
    @Roles.Restaurant
    @PostMapping("/restaurants/{id}/menu")
    public MenuItem addMenuItem(@PathVariable UUID id, @RequestBody MenuItem item) {
        ownRestaurant(id);  // throws 404 if the restaurant doesn't exist or the caller doesn't own it
        validate(item);
        item.restaurantId = id;
        return menu.create(item);
    }

    // changing price / availability
    @JsonView(Views.Everyone.class)
    @Roles.Restaurant
    @PutMapping("/restaurants/{id}/menu/{itemId}")
    public MenuItem updateMenuItem(@PathVariable UUID id, @PathVariable UUID itemId, @RequestBody MenuItem item) {
        ownRestaurant(id);  // throws 404 if the restaurant doesn't exist or the caller doesn't own it
        if (item.priceCents <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "price must be above zero");
        }
        item.restaurantId = id;
        item.id = itemId;
        MenuItem updated = menu.update(item);
        if (updated == null) throw new NotFoundException("menu item not found");
        return updated;
    }

    // view menu, only available items
    @JsonView(Views.Everyone.class)
    @Roles.Customer
    @GetMapping("/restaurants/{id}/menu")
    public List<MenuItem> getMenu(@PathVariable UUID id) {
        orNotFound(restaurants.getById(id));
        return menu.getByRestaurant(id).stream()
                .filter(i -> i.available)
                .toList();
    }

    private void validate(MenuItem item) {
        if (item.name == null || item.name.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "name is required");
        }
        if (item.priceCents <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "price must be above zero");
        }
    }
    // 404 helper
    private Restaurant orNotFound(Restaurant r) {
        if (r == null) {
            throw new NotFoundException("restaurant not found");
        }
        return r;
    }

    // the restaurant if it exists AND the caller owns it; otherwise 404
    private Restaurant ownRestaurant(UUID id) {
        Restaurant r = restaurants.getById(id);
        if (r == null || !me.id().equals(r.ownerId)) throw new NotFoundException("restaurant not found");
        return r;
    }
}