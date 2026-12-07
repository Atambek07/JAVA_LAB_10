package kg.course.library.service;

/** ЛР 10, задание 2: шестое правило выдачи — у читателя есть неоплаченные штрафы (409). */
public class UnpaidFinesException extends LibraryException {
    public UnpaidFinesException(String message) {
        super(message);
    }
}
