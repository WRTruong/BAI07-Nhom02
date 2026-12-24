import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;

// Nhom 02 - gui tep qua TCP.
// Thu tu: magic G021 -> ten tep + '\n' -> kich thuoc (8 byte) ->
//         noi dung theo CHUNK_SIZE -> checksum SHA-256 (32 byte) -> nhan OK/FAIL.
public class TcpFileSender {

    private static final int CONNECT_TIMEOUT_MS = 15_000;
    private static final int CONNECT_ATTEMPTS = 3;
    private static final int READ_TIMEOUT_MS = 60_000;

    public static void run(String[] args) throws IOException {
        String host = Main.getStringArg(args, "--host", "localhost");
        int port = Main.getIntArg(args, "--port", AppConfig.TCP_PORT);
        String fileArg = Main.getStringArg(args, "--file", "testdata/test50mb.bin");
        Path file = Paths.get(fileArg);
        int lossPercent = Main.getIntArg(args, "--loss", 0);
        String csvArg = Main.getStringArg(args, "--csv", "docs/measurements.csv");

        FileUtil.validateFile(file);

        String fileName = file.getFileName().toString();
        if (!FileUtil.isSafeFileName(fileName)) {
            throw new IOException("Ten tep khong hop le: " + fileName);
        }

        long fileSize = Files.size(file);
        byte[] checksum = ChecksumUtil.sha256(file);
        String checksumHex = ChecksumUtil.toHex(checksum);

        System.out.println("[TCP Sender] Ket noi " + host + ":" + port);
        System.out.println("[TCP Sender] Tep: " + file + " (" + fileSize + " byte)");
        System.out.println("[TCP Sender] SHA-256: " + checksumHex);

        try (Socket socket = connectWithRetry(host, port)) {
            try (DataOutputStream out = new DataOutputStream(
                    new BufferedOutputStream(socket.getOutputStream()));
                 DataInputStream in = new DataInputStream(
                         new BufferedInputStream(socket.getInputStream()))) {

                out.write(AppConfig.MAGIC.getBytes(StandardCharsets.US_ASCII));
                out.write(fileName.getBytes(StandardCharsets.UTF_8));
                out.writeByte('\n');
                out.writeLong(fileSize);

                long startNs = System.nanoTime();

                try (InputStream fileIn = new BufferedInputStream(Files.newInputStream(file))) {
                    byte[] buffer = new byte[AppConfig.CHUNK_SIZE];
                    long sent = 0;
                    int lastPercent = -1;
                    int read;
                    while ((read = fileIn.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                        sent += read;
                        int percent = fileSize == 0 ? 100 : (int) (sent * 100 / fileSize);
                        if (percent >= lastPercent + 10 || percent == 100) {
                            System.out.printf(Locale.ROOT,
                                    "[TCP Sender] Tien do: %d%%%n", percent);
                            lastPercent = percent;
                        }
                    }
                    if (sent != fileSize) {
                        throw new IOException("Kich thuoc tep thay doi khi dang gui: "
                                + sent + " != " + fileSize);
                    }
                }

                out.write(checksum);
                out.flush();

                String status = StreamUtil.readLineUtf8(in, 4096);
                long elapsedNs = System.nanoTime() - startNs;
                double elapsedMs = elapsedNs / 1_000_000.0;
                double elapsedSec = Math.max(elapsedNs / 1_000_000_000.0, 1e-9);
                double mbPerSec = (fileSize / 1048576.0) / elapsedSec;
                double mbps = (fileSize * 8.0 / 1_000_000.0) / elapsedSec;
                boolean ok = status != null && status.startsWith("OK");

                System.out.println("[TCP Sender] Phan hoi server: "
                        + (status == null ? "(khong co)" : status));
                System.out.printf(Locale.ROOT,
                        "[TCP Sender] Ket qua: %d byte trong %.1f ms | %.2f MB/s | %.2f Mbps%n",
                        fileSize, elapsedMs, mbPerSec, mbps);
                if (ok) {
                    System.out.println("[TCP Sender] Gui thanh cong. SHA-256 khop.");
                } else {
                    System.out.println("[TCP Sender] Gui THAT BAI.");
                }

                if (csvArg != null && !csvArg.isBlank() && ok) {
                    MeasurementLogger.appendMeasurement(Paths.get(csvArg), "tcp", lossPercent,
                            fileName, fileSize, elapsedMs, mbPerSec, mbps,
                            null, null, null, null, ok ? "OK" : "FAIL", checksumHex);
                    System.out.println("[TCP Sender] Da ghi so lieu: " + Paths.get(csvArg));
                }

                if (!ok) {
                    throw new IOException("Server bao FAIL: " + status);
                }
            }
        }
    }

    // Khi mang mat goi cao, goi SYN/SYN-ACK co the bi mat va lan ket noi dau timeout.
    // Thu lai vai lan truoc khi bao loi.
    private static Socket connectWithRetry(String host, int port) throws IOException {
        IOException lastError = null;
        for (int attempt = 1; attempt <= CONNECT_ATTEMPTS; attempt++) {
            Socket socket = new Socket();
            try {
                socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
                socket.setTcpNoDelay(true);
                socket.setSoTimeout(READ_TIMEOUT_MS);
                return socket;
            } catch (IOException e) {
                lastError = e;
                try {
                    socket.close();
                } catch (IOException ignored) {
                }
                if (attempt < CONNECT_ATTEMPTS) {
                    System.out.println("[TCP Sender] Ket noi that bai (lan " + attempt + "/"
                            + CONNECT_ATTEMPTS + "): " + e.getMessage() + " - thu lai...");
                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new IOException("Bi ngat khi dang ket noi", ie);
                    }
                }
            }
        }
        throw lastError == null ? new IOException("Khong ket noi duoc toi server") : lastError;
    }
}
