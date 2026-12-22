import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

// Ghi so lieu do vao file CSV de doi chieu khi demo.
public class MeasurementLogger {

    private final Path file;

    public MeasurementLogger(Path file) throws IOException {
        this.file = file;
        if (file.getParent() != null) {
            Files.createDirectories(file.getParent());
        }
        if (!Files.exists(file)) {
            Files.createFile(file);
        }
    }

    public void append(String line) throws IOException {
        try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(
                file, StandardOpenOption.APPEND))) {
            out.println(line);
        }
    }

    public Path getFile() {
        return file;
    }
}
