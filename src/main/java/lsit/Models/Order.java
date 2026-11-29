package lsit.Models;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonView;
import lsit.Exceptions.ConflictException;

// entity and aggregate root, one order from a customer to a restaurant
// all status changes go through the methods below, so the rules live in one place
// a method throws a conflict exception when the change is not allowed in the current status
public class Order {
    @JsonView(Views.Everyone.class) public UUID id;               // made by the repository
    public String customerId;                                      // user id of the customer, never sent to the client
    @JsonView(Views.Everyone.class) public UUID restaurantId;
    @JsonView({Views.Customer.class, Views.RestaurantOwner.class})
    public List<OrderLine> lines = new ArrayList<>();              // at least one line, never changes after placing
    @JsonView({Views.Customer.class, Views.Courier.class})
    public Address deliveryAddress;
    @JsonView({Views.Customer.class, Views.RestaurantOwner.class})
    public long totalCents;                                        // worked out from the lines, never from the client
    @JsonView(Views.Everyone.class) public OrderStatus status;
    public String courierId;                                       // user id of the courier, empty until claimed
    @JsonView({Views.Customer.class, Views.RestaurantOwner.class})
    public String rejectionReason;                                 // only set when rejected

    // time of each step, set by the method that reaches that step
    @JsonView({Views.Customer.class, Views.RestaurantOwner.class}) public Instant placedAt;
    @JsonView({Views.Customer.class, Views.RestaurantOwner.class}) public Instant acceptedAt;
    @JsonView(Views.Everyone.class) public Instant readyAt;       // couriers need this one too
    @JsonView({Views.Customer.class, Views.RestaurantOwner.class}) public Instant pickedUpAt;
    @JsonView({Views.Customer.class, Views.RestaurantOwner.class}) public Instant deliveredAt;

    // builds a new order in status placed and works out the total
    // the id is left empty, the repository sets it when saving
    public static Order place(String customerId, UUID restaurantId, List<OrderLine> lines, Address deliveryAddress) {
        Order o = new Order();
        o.customerId = customerId;
        o.restaurantId = restaurantId;
        o.lines = new ArrayList<>(lines);
        o.deliveryAddress = deliveryAddress;
        o.totalCents = 0;
        for (OrderLine line : lines) {
            o.totalCents += line.lineTotalCents();
        }
        o.status = OrderStatus.PLACED;
        o.placedAt = Instant.now();
        return o;
    }

    // restaurant accepts the order
    public void accept() {
        requireStatus(OrderStatus.PLACED, "accept");
        status = OrderStatus.ACCEPTED;
        acceptedAt = Instant.now();
    }

    // restaurant rejects the order and says why
    public void reject(String reason) {
        requireStatus(OrderStatus.PLACED, "reject");
        status = OrderStatus.REJECTED;
        rejectionReason = reason;
    }

    // customer cancels, only allowed before the restaurant accepted
    public void cancel() {
        requireStatus(OrderStatus.PLACED, "cancel");
        status = OrderStatus.CANCELLED;
    }

    // restaurant says the food is ready
    public void markReady() {
        requireStatus(OrderStatus.ACCEPTED, "mark ready");
        status = OrderStatus.READY_FOR_PICKUP;
        readyAt = Instant.now();
    }

    // courier takes the order, this can only happen once
    // the status does not change, only the courier is set
    public void claim(String courierId) {
        if (!claimable()) {
            throw new ConflictException("order " + id + " cannot be claimed");
        }
        this.courierId = courierId;
    }

    // courier picks up the food, the controller checks that the caller is this courier
    public void pickUp() {
        requireStatus(OrderStatus.READY_FOR_PICKUP, "pick up");
        if (courierId == null) {
            throw new ConflictException("order " + id + " has no courier yet");
        }
        status = OrderStatus.PICKED_UP;
        pickedUpAt = Instant.now();
    }

    // courier hands the food to the customer
    public void deliver() {
        requireStatus(OrderStatus.PICKED_UP, "deliver");
        status = OrderStatus.DELIVERED;
        deliveredAt = Instant.now();
    }

    // true when a courier may still claim this order
    // it does not start with is so json does not send it as a field
    public boolean claimable() {
        boolean rightStatus = status == OrderStatus.ACCEPTED || status == OrderStatus.READY_FOR_PICKUP;
        return rightStatus && courierId == null;
    }

    // throws a conflict when the order is not in the expected status
    private void requireStatus(OrderStatus expected, String action) {
        if (status != expected) {
            throw new ConflictException("cannot " + action + " order " + id + " in status " + status);
        }
    }
}
