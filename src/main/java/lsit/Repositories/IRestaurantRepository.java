package lsit.Repositories;

import java.util.List;
import java.util.UUID;
import lsit.Models.Restaurant;

/**
 * Controllers depend only on this interface, never on how
 * restaurants are stored. This repo enforces consistency, it
 * generates ids and only allow chnages the business process permits. 
 */

public interface IRestaurantRepository {
    Restaurant create(Restaurant r);            // stores new restaurant
    Restaurant getById(UUID id);                // retrieves restaurant by id
    List<Restaurant> getAll();                  // retrieves all restaurants
    Restaurant setOpen(UUID id, boolean open);  // sets restaurant's open status
}
