package ua.edu.sumdu.personnel.service;

import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import ua.edu.sumdu.personnel.model.Snapshot;
import java.io.IOException;
import java.nio.file.*;

public final class JsonService {
    private static final int MAX_BYTES = 20 * 1024 * 1024;
    private final ObjectMapper mapper = JsonMapper.builder().addModule(new JavaTimeModule())
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .enable(SerializationFeature.INDENT_OUTPUT).build();

    public Snapshot read(Path file) throws IOException {
        byte[] bytes;
        try (var stream = Files.newInputStream(file)) { bytes = stream.readNBytes(MAX_BYTES + 1); }
        if (bytes.length > MAX_BYTES) throw new IllegalArgumentException("JSON файл має бути не більшим за 20 МБ.");
        Snapshot snapshot = mapper.readValue(bytes, Snapshot.class);
        Validation.snapshot(snapshot);
        return snapshot;
    }
    public void write(Path file, Snapshot snapshot) throws IOException {
        Validation.snapshot(snapshot);
        Path absolute = file.toAbsolutePath();
        Path temp = Files.createTempFile(absolute.getParent(), ".personnel-", ".tmp");
        try {
            mapper.writeValue(temp.toFile(), snapshot);
            try { Files.move(temp, absolute, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException e) { Files.move(temp, absolute, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temp); }
    }
}
