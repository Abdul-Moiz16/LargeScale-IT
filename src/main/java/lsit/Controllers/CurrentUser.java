package lsit.Controllers;

// the logged-in user's id (issuer#sub); an interface so tests can pass a fake user as a lambda
@FunctionalInterface
public interface CurrentUser {
    String id();
}