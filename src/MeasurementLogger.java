import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.OffsetDateTime;
import java.util.Locale;

// Ghi so lieu do vao file CSV de doi chieu khi demo.
public final class MeasurementLogger {

    public static final String CSV_HEADER =
            "timestamp,mode,loss_percent,file,bytes,elapsed_ms,mb_per_s,mbps,"
            + "retransmissions,total_packets,actual_loss_percent,window,status,sha256";

    private final Path file;

    public MeasurementLogger(Path file) throws IOException {
        this.file = file;
        if (file.getParent() != null) {
            Files.createDirectories(file.getParent());
        }
        if (!Files.exists(file)) {
            Files.createFile(file);
        }
        if (Files.size(file) == 0) {
            append(CSV_HEADER);
        }
    }

    public void append(String line) throws IOException {
        try (BufferedWriter out = Files.newBufferedWriter(
                file, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
            out.write(line);
            out.write('\n');
        }
    }

    public static void appendMeasurement(Path csvPath, String mode, int lossPercent,
            String fileName, long bytes, double elapsedMs, double mbPerSec, double mbps,
            String retransmissions, String totalPackets, String actualLossPercent,
            String window, String status, String sha256) throws IOException {
        MeasurementLogger logger = new MeasurementLogger(csvPath);
        String row = String.join(",",
                csvField(OffsetDateTime.now().toString()),
                csvField(mode),
                String.valueOf(lossPercent),
                csvField(fileName),
                String.valueOf(bytes),
                String.format(Locale.ROOT, "%.1f", elapsedMs),
                String.format(Locale.ROOT, "%.2f", mbPerSec),
                String.format(Locale.ROOT, "%.2f", mbps),
                retransmissions == null ? "" : retransmissions,
                totalPackets == null ? "" : totalPackets,
                actualLossPercent == null ? "" : actualLossPercent,
                window == null ? "" : window,
                csvField(status),
                csvField(sha256));
        logger.append(row);
    }

    private static String csvField(String value) {
        String v = value == null ? "" : value;
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }
}
