package lsit.Models;

// all the states an order can be in
// the allowed moves between them are checked in the order class
public enum OrderStatus {
    PLACED,
    ACCEPTED,
    REJECTED,
    CANCELLED,
    READY_FOR_PICKUP,
    PICKED_UP,
    DELIVERED
}
