package lsit.Models;

import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonView;

// value object, one line of an order
// name and price are copied from the menu item when the order is placed
// so changing the menu later does not change old orders
public class OrderLine {
    @JsonView(Views.Everyone.class) public UUID menuItemId;
    @JsonView(Views.Everyone.class) public String name;
    @JsonView(Views.Everyone.class) public long unitPriceCents;
    @JsonView(Views.Everyone.class) public int quantity;        // at least 1

    // price of this line, unit price times quantity
    public long lineTotalCents() {
        return unitPriceCents * quantity;
    }
}
