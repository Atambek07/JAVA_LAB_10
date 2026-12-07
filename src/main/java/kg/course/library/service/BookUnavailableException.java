package kg.course.library.service;

public class BookUnavailableException extends LibraryException {

    private static final long serialVersionUID = 1L;
    public BookUnavailableException(String message) {
        super(message);
    }
}
