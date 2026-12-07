package kg.course.library.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** ЛР 2, задание 6 (перенесено из LibraryLab2Test в ЛР 10): разбор CSV каталога. */
class BookCsvImporterTest {

    @Test
    void testImportBooks(@TempDir Path tempDir) throws IOException {
        Path csvFile = tempDir.resolve("test_books.csv");
        List<String> lines = List.of(
                "isbn;title;authors;year;copies",
                "978-5-4461-0914-9;Java. Эффективное программирование;Джошуа Блох;2019;2",
                "978-5-17-090630-2;Война и мир;Л. Н. Толстой;2015;1",
                "978-5-4461-0960-6;Чистый код;Роберт Мартин;2019;1",
                "978-5-4461-1101-2;Java. Библиотека профессионала;Кей Хорстманн, Гари Корнелл;2022;3",
                "123-456;Книга с неверным ISBN;Автор;2020;1",
                "978-0-306-40615-7;Книга без автора;;2020;1",
                "978-0-262-03384-8;Алгоритмы;Кормен, Лейзерсон, Ривест;год;1",
                "978-0-13-468599-1;Неполная строка;Автор"
        );
        Files.write(csvFile, lines);

        BookCsvImporter importer = new BookCsvImporter();
        ImportResult result = importer.importBooks(csvFile);

        assertEquals(4, result.imported().size());
        assertEquals(4, result.errors().size());
        assertTrue(result.errors().get(0).startsWith("Строка 6:"));
        assertTrue(result.errors().get(1).startsWith("Строка 7:"));
        assertTrue(result.errors().get(2).startsWith("Строка 8:"));
        assertTrue(result.errors().get(3).startsWith("Строка 9:"));
    }
}
