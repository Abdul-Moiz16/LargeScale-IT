package lsit.Models;

import com.fasterxml.jackson.annotation.JsonView;

// value object, a postal address
// it has no id of its own, it is stored inside a restaurant or an order
// two addresses with the same fields are the same address
public class Address {
    @JsonView(Views.Everyone.class) public String street;
    @JsonView(Views.Everyone.class) public String city;
    @JsonView(Views.Everyone.class) public String houseNumber;
    @JsonView(Views.Everyone.class) public String postalCode;
}
