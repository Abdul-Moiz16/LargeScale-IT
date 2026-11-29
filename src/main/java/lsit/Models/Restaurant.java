package lsit.Models;

import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonView;

// entity and aggregate root, a restaurant that receives orders
// its identity is the id, which stays the same even if the name or address change
// menu items and orders only store its id, never the object itself
public class Restaurant {
    @JsonView(Views.Everyone.class) public UUID id;          // made by the repository, never by the client
    public String ownerId;                                    // user id of the owner, never sent to the client
    @JsonView(Views.Everyone.class) public String name;      // required
    @JsonView(Views.Everyone.class) public Address address;  // where couriers pick up the food
    @JsonView(Views.Everyone.class) public boolean open;     // orders are only taken while open, starts closed
}
