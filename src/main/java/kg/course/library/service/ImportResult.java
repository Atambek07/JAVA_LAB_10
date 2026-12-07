package kg.course.library.service;

import java.util.List;

public record ImportResult(List<ImportedBook> imported, List<String> errors) {}
