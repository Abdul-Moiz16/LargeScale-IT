package lsit.Exceptions;

// thrown when a change is not allowed right now
// for example an illegal status change, an order that is already claimed
// or a write that lost the race against another user
// the controllers turn this into a 409 conflict answer
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
