package ua.edu.sumdu.personnel.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.edu.sumdu.personnel.model.*;
import java.math.BigDecimal;
import java.nio.file.*;
import java.time.*;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class JsonServiceTest {
    @TempDir Path directory;
    private final JsonService json = new JsonService();
    private Snapshot data() { return new Snapshot(1,Instant.parse("2026-01-01T00:00:00Z"),List.of(new Department(1,"Розробка","Суми")),
            List.of(new Employee(1,"Яценко","Вадим","Сергійович","Розробник",new BigDecimal("12345.67"),LocalDate.of(2024,1,1),1,null))); }
    @Test void roundTripPreservesUnicodeDecimalAndDates() throws Exception {
        Path file = directory.resolve("дані.json"); json.write(file,data());
        assertEquals(data(),json.read(file));
        assertTrue(Files.readString(file).contains("Яценко"));
        try (var files = Files.list(directory)) { assertEquals(1,files.count()); }
    }
    @Test void malformedFileDoesNotOverwriteExistingExport() throws Exception {
        Path file = directory.resolve("data.json"); json.write(file,data());
        String original = Files.readString(file);
        assertThrows(IllegalArgumentException.class,() -> json.write(file,new Snapshot(7,Instant.now(),List.of(),List.of())));
        assertEquals(original,Files.readString(file));
    }
    @Test void duplicateKeysUnknownFieldsAndTrailingDocumentsAreRejected() throws Exception {
        Path file = directory.resolve("bad.json"); json.write(file,data()); String valid = Files.readString(file);
        Files.writeString(file,valid.replace("\"schemaVersion\" : 1","\"schemaVersion\" : 1, \"schemaVersion\" : 1"));
        assertThrows(Exception.class,() -> json.read(file));
        Files.writeString(file,valid.replaceFirst("\\{","{\"unknown\":0,")); assertThrows(Exception.class,() -> json.read(file));
        Files.writeString(file,valid + " {}"); assertThrows(Exception.class,() -> json.read(file));
    }
    @Test void oversizedInputIsRejected() throws Exception {
        Path file = directory.resolve("large.json"); Files.write(file,new byte[20*1024*1024+1]);
        assertThrows(IllegalArgumentException.class,() -> json.read(file));
    }
}
