package lsit.Models;

// marker interfaces for json views
// a controller method picks one view and only the fields marked with that view are sent back
// this way every role only sees the data it needs
public class Views {

    // fields that every role is allowed to see
    public interface Everyone {}

    // extra fields for customers
    public interface Customer extends Everyone {}

    // extra fields for the restaurant owner
    public interface RestaurantOwner extends Everyone {}

    // extra fields for couriers
    public interface Courier extends Everyone {}
}
