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

@RestController
public class OrderController {

    // placeholder until Lab 3 login; then this becomes the real logged-in user's issuer#sub
    private static final String DEV_USER = "dev-user";

    private final IOrderRepo orders;
    private final IRestaurantRepo restaurants;
    private final IMenuItemRepo menu;

    public OrderController(IOrderRepo orders, IRestaurantRepo restaurants, IMenuItemRepo menu) {
        this.orders = orders;
        this.restaurants = restaurants;
        this.menu = menu;
    }

    // customer places an order; name and price are copied from the menu (snapshot)
    @JsonView(Views.Customer.class)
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

        return orders.create(Order.place(DEV_USER, r.id, lines, request.deliveryAddress));
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    // customer's own orders
    @JsonView(Views.Customer.class)
    @GetMapping("/orders/mine")
    public List<Order> myOrders() {
        return orders.getByCustomer(DEV_USER);
    }

    // one of the customer's own orders
    @JsonView(Views.Customer.class)
    @GetMapping("/orders/{id}")
    public Order myOrder(@PathVariable UUID id) {
        return ownOrder(id);
    }

    // customer cancels, only while PLACED (the Order itself enforces that)
    @JsonView(Views.Customer.class)
    @PostMapping("/orders/{id}/cancel")
    public Order cancel(@PathVariable UUID id) {
        ownOrder(id);
        return orders.update(id, Order::cancel);
    }

    // the order if it exists AND belongs to the caller; otherwise 404 (don't reveal other people's orders)
    private Order ownOrder(UUID id) {
        Order o = orders.getById(id);
        if (o == null || !o.customerId.equals(DEV_USER)) throw new NotFoundException("order not found");
        return o;
    }

}