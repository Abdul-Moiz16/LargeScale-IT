package lsit.Repositories;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import lsit.Models.Order;

/**
 * Storage for orders. Controllers never change an order directly they pass the
 * change to update(), and the repo applies it atomically. In memory that uses
 * ConcurrentHashMap.computeIfPresent, in S3 (Lab 4) ETag + If-Match. Same
 * contract for both, so controllers don't change when storage does.
 */
public interface IOrderRepo {
    Order create(Order o);                                  // sets the id; Order.place(...) already set status and total
    Order getById(UUID id);                                 // null if not found
    List<Order> getByCustomer(String customerId);           // step 8: my orders
    List<Order> getActiveByRestaurant(UUID restaurantId);   // step 10: PLACED, ACCEPTED or READY_FOR_PICKUP
    List<Order> getClaimable();                             // step 14: orders a courier may claim
    Order update(UUID id, Consumer<Order> change);          // applies change atomically; null if not found
}