package kg.course.library.service;

public class NotFoundException extends LibraryException {

    private static final long serialVersionUID = 1L;
    public NotFoundException(String message) {
        super(message);
    }
}
