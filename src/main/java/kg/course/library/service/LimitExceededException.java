package kg.course.library.service;

public class LimitExceededException extends LibraryException {
    public LimitExceededException(String message) {
        super(message);
    }
}
