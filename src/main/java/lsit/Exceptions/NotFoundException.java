package lsit.Exceptions;

// thrown when a restaurant, menu item or order does not exist
// also thrown when it exists but belongs to someone else, so other users cannot guess ids
// the controllers turn this into a 404 not found answer
public class NotFoundException extends RuntimeException {
    public NotFoundException(String message) {
        super(message);
    }
}
