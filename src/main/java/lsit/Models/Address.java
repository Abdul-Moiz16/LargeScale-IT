package lsit.Models;
/**
 * Value object (DDD), a postal address.
 * Has no id of its own, it only describes something else and is embedded
 * inside Restaurant (pickup location) and Order (delivery address).
 * Two addresses with the same fields are the same address.
 */

public class Address {
    public String street;
    public String city;
    public String houseNumber;
    public String postalCode;
    
}
