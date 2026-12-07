package kg.course.library.service;

public class BookUnavailableException extends LibraryException {
    public BookUnavailableException(String message) {
        super(message);
    }
}
