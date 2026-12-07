package kg.course.library.service;

public class OverdueException extends LibraryException {

    private static final long serialVersionUID = 1L;
    public OverdueException(String message) {
        super(message);
    }
}
