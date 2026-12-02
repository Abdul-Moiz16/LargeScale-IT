package lsit.Repositories;

import java.util.List;
import java.util.UUID;
import lsit.Models.Restaurant;

// controllers only use this interface, they never know how restaurants are stored
// the repo keeps the data consistent, it makes the ids and only allows changes the process permits
public interface IRestaurantRepo {
    Restaurant create(Restaurant r);            // stores new restaurant
    Restaurant getById(UUID id);                // retrieves restaurant by id
    List<Restaurant> getAll();                  // retrieves all restaurants
    List<Restaurant> getOpen();                 // retrieves only the open restaurants
    Restaurant setOpen(UUID id, boolean open);  // sets restaurant open status
}
