package lsit.Models;

import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonView;

// entity and aggregate root, one dish on the menu of a restaurant
// it is its own aggregate so menu changes do not block the restaurant
public class MenuItem {
    @JsonView(Views.Everyone.class) public UUID id;             // made by the repository
    @JsonView(Views.Everyone.class) public UUID restaurantId;   // the restaurant this item belongs to
    @JsonView(Views.Everyone.class) public String name;
    @JsonView(Views.Everyone.class) public String description;
    @JsonView(Views.Everyone.class) public long priceCents;     // must be above zero, cents avoid rounding errors
    @JsonView(Views.Everyone.class) public boolean available;   // false when sold out
}
