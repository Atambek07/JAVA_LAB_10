package kg.course.library.service;

/** ЛР 7, задание 4: содержимое файла не PNG и не JPEG — 415 Unsupported Media Type. */
public class UnsupportedFileTypeException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public UnsupportedFileTypeException(String message) {
        super(message);
    }
}
