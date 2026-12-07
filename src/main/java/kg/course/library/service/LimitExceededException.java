package kg.course.library.service;

public class LimitExceededException extends LibraryException {

    private static final long serialVersionUID = 1L;
    public LimitExceededException(String message) {
        super(message);
    }
}
