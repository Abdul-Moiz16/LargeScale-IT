package lsit.Controllers;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.annotation.JsonView;

import lsit.Exceptions.ConflictException;
import lsit.Exceptions.NotFoundException;
import lsit.Models.MenuItem;
import lsit.Models.Order;
import lsit.Models.OrderLine;
import lsit.Models.Restaurant;
import lsit.Models.Views;
import lsit.Repositories.IMenuItemRepo;
import lsit.Repositories.IOrderRepo;
import lsit.Repositories.IRestaurantRepo;
import lsit.Roles;

@RestController
public class OrderController {

    private final IOrderRepo orders;
    private final IRestaurantRepo restaurants;
    private final IMenuItemRepo menu;
    private final CurrentUser me;

    public OrderController(IOrderRepo orders, IRestaurantRepo restaurants, IMenuItemRepo menu, CurrentUser me) {
        this.orders = orders;
        this.restaurants = restaurants;
        this.menu = menu;
        this.me = me;
    }

    // customer places an order; name and price are copied from the menu (snapshot)
    @JsonView(Views.Customer.class)
    @Roles.Customer
    @PostMapping("/orders")
    public Order place(@RequestBody @JsonView(Views.Customer.class) Order request) {
        Restaurant r = restaurants.getById(request.restaurantId);
        if (r == null) throw new NotFoundException("restaurant not found");
        if (!r.open) throw new ConflictException("restaurant is closed");
        if (request.deliveryAddress == null) throw badRequest("delivery address is required");
        if (request.lines == null || request.lines.isEmpty()) throw badRequest("order needs at least one line");

        List<OrderLine> lines = new ArrayList<>();
        for (OrderLine wanted : request.lines) {
            if (wanted.quantity < 1) throw badRequest("quantity must be at least 1");
            MenuItem item = menu.getById(r.id, wanted.menuItemId);
            if (item == null || !item.available) throw badRequest("menu item not available: " + wanted.menuItemId);

            OrderLine line = new OrderLine();
            line.menuItemId = item.id;
            line.name = item.name;                  // copied from the menu, never from the client
            line.unitPriceCents = item.priceCents;  // same: the client can't choose its own price
            line.quantity = wanted.quantity;
            lines.add(line);
        }

        return orders.create(Order.place(me.id(), r.id, lines, request.deliveryAddress));
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    // customer's own orders
    @JsonView(Views.Customer.class)
    @Roles.Customer
    @GetMapping("/orders/mine")
    public List<Order> myOrders() {
        return orders.getByCustomer(me.id());
    }

    // one of the customer's own orders
    @JsonView(Views.Customer.class)
    @Roles.Customer
    @GetMapping("/orders/{id}")
    public Order myOrder(@PathVariable UUID id) {
        return ownOrder(id);
    }

    // customer cancels, only while PLACED (the Order itself enforces that)
    @JsonView(Views.Customer.class)
    @Roles.Customer
    @PostMapping("/orders/{id}/cancel")
    public Order cancel(@PathVariable UUID id) {
        ownOrder(id);
        return orders.update(id, Order::cancel);
    }

    // the order if it exists AND belongs to the caller; otherwise 404 (don't reveal other people's orders)
    private Order ownOrder(UUID id) {
        Order o = orders.getById(id);
        if (o == null || !o.customerId.equals(me.id())) throw new NotFoundException("order not found");
        return o;
    }

    // the restaurant sees its active orders (placed, accepted, ready)
    @JsonView(Views.RestaurantOwner.class)
    @Roles.Restaurant
    @GetMapping("/restaurants/{id}/orders")
    public List<Order> incoming(@PathVariable UUID id) {
        Restaurant r = restaurants.getById(id);
        if (r == null || !me.id().equals(r.ownerId)) throw new NotFoundException("restaurant not found");
        return orders.getActiveByRestaurant(id);
    }

    // restaurant accepts
    @JsonView(Views.RestaurantOwner.class)
    @Roles.Restaurant
    @PostMapping("/orders/{id}/accept")
    public Order accept(@PathVariable UUID id) {
        restaurantOrder(id);
        return orders.update(id, Order::accept);
    }

    // why the order is rejected
    public record RejectRequest(String reason) {}

    // restaurant rejects with a reason
    @JsonView(Views.RestaurantOwner.class)
    @Roles.Restaurant
    @PostMapping("/orders/{id}/reject")
    public Order reject(@PathVariable UUID id, @RequestBody RejectRequest body) {
        if (body == null || body.reason() == null || body.reason().isBlank()) {
            throw badRequest("reason is required");
        }
        restaurantOrder(id);
        return orders.update(id, o -> o.reject(body.reason()));
    }

    //  restaurant marks the food ready for pickup
    @JsonView(Views.RestaurantOwner.class)
    @Roles.Restaurant
    @PostMapping("/orders/{id}/ready")
    public Order ready(@PathVariable UUID id) {
        restaurantOrder(id);
        return orders.update(id, Order::markReady);
    }

    // the order if it exists AND the caller owns its restaurant; otherwise 404
    private Order restaurantOrder(UUID id) {
        Order o = orders.getById(id);
        if (o == null) throw new NotFoundException("order not found");
        Restaurant r = restaurants.getById(o.restaurantId);
        if (r == null || !me.id().equals(r.ownerId)) throw new NotFoundException("order not found");
        return o;
    }

    // courier sees orders that are accepted or ready and have no courier yet
    @JsonView(Views.Courier.class)
    @Roles.Courier
    @GetMapping("/orders/claimable")
    public List<Order> claimable() {
        return orders.getClaimable();
    }

    // courier claims an order; only one courier can win (atomic update + Order.claim)
    @JsonView(Views.Courier.class)
    @Roles.Courier
    @PostMapping("/orders/{id}/claim")
    public Order claim(@PathVariable UUID id) {
        if (orders.getById(id) == null) throw new NotFoundException("order not found");
        return orders.update(id, o -> o.claim(me.id()));
    }

    // the assigned courier picks up the food
    @JsonView(Views.Courier.class)
    @Roles.Courier
    @PostMapping("/orders/{id}/pickup")
    public Order pickUp(@PathVariable UUID id) {
        courierOrder(id);
        return orders.update(id, Order::pickUp);
    }

    // the assigned courier delivers
    @JsonView(Views.Courier.class)
    @Roles.Courier
    @PostMapping("/orders/{id}/deliver")
    public Order deliver(@PathVariable UUID id) {
        courierOrder(id);
        return orders.update(id, Order::deliver);
    }

    // the order if it exists AND the caller is its courier; otherwise 404
    private Order courierOrder(UUID id) {
        Order o = orders.getById(id);
        if (o == null || !me.id().equals(o.courierId)) throw new NotFoundException("order not found");
        return o;
    }

}