package lsit.Controllers;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import com.fasterxml.jackson.annotation.JsonView;
import lsit.Models.Views;

import lsit.Models.Restaurant;
import lsit.Repositories.IRestaurantRepo;
import lsit.Exceptions.NotFoundException;

@RestController  // spring send web req to this class and return values are turned into JSON automatically
public class RestaurantController {

    private final IRestaurantRepo restaurants;

    public RestaurantController(IRestaurantRepo restaurants) {
        this.restaurants = restaurants;
    }

    @JsonView(Views.Everyone.class)
    @PostMapping("/restaurants") // post means create new resource, in this case a restaurant and requestbody spring turns the JSON sent by client into res object
    public Restaurant register(@RequestBody Restaurant r) {
        if (r.name == null || r.name.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Restaurant name is required");
        }
        return restaurants.create(r);
    }
    
    @JsonView(Views.Everyone.class)
    @PostMapping("/restaurants/{id}/open")              // id in the path and PathVariable means spring takes id from url
    public Restaurant open(@PathVariable UUID id) {
        return orNotFound(restaurants.setOpen(id, true));
    }
    
    @JsonView(Views.Everyone.class)
    @PostMapping("/restaurants/{id}/close")
    public Restaurant close(@PathVariable UUID id) {
        return orNotFound(restaurants.setOpen(id, false));
    }
    
    @JsonView(Views.Everyone.class)
    @GetMapping("/restaurants")         
    public List<Restaurant> list(@RequestParam(defaultValue = "false") boolean open) {          // requestparam reads ?open=true from the url witout it default is false
        return restaurants.getAll().stream()
                .filter(r -> !open || r.open)
                .toList();
    }
    
    @JsonView(Views.Everyone.class)
    @GetMapping("/restaurants/{id}")
    public Restaurant get(@PathVariable UUID id) {
        return orNotFound(restaurants.getById(id));
    }
    // 404 helper
    private Restaurant orNotFound(Restaurant r) {
        if (r == null) {
            throw new NotFoundException("restaurant not found");
        }
        return r;
    }
}