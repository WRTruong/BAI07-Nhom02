import java.io.BufferedInputStream;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.OffsetDateTime;
import java.util.Locale;

// THANH VIEN 2: cai dat UDP stop-and-wait.
// Co che: gui 1 goi, cho ACK, timeout thi gui lai.
//
// Trinh tu mot lan truyen:
//   1. DATA seq 0: metadata "<ten tep>\n<kich thuoc>"
//   2. DATA seq 1..N: tung chunk du lieu (CHUNK_SIZE byte)
//   3. FIN seq N+1: SHA-256 cua tep (32 byte)
// Moi goi phai nhan ACK dung so thu tu truoc khi gui goi tiep theo.
public class UdpStopAndWaitSender {

    private static final String CSV_HEADER =
            "timestamp,mode,loss_percent,file,bytes,elapsed_ms,mb_per_s,mbps,status,sha256";
    private static final String EVENT_HEADER = "timestamp,seq,event,attempt,rtt_ms";

    private static final class Stats {
        long retransmissions;
        long timeouts;
        long invalidMagic;
    }

    public static void run(String[] args) throws IOException {
        String host = Main.getStringArg(args, "--host", "127.0.0.1");
        int port = Main.getIntArg(args, "--port", AppConfig.UDP_PORT);
        Path file = Paths.get(Main.getStringArg(args, "--file", "testdata/test50mb.bin"));
        int lossPercent = Main.getIntArg(args, "--loss", 0);
        String csvArg = Main.getStringArg(args, "--csv", "docs/measurements.csv");
        String eventsArg = Main.getStringArg(args, "--events", "docs/udp-sw-events.csv");
        int timeoutMs = Main.getIntArg(args, "--timeout", AppConfig.TIMEOUT_MS);

        if (!Files.exists(file)) {
            System.out.println("Khong tim thay tep: " + file);
            return;
        }
        if (!Files.isRegularFile(file)) {
            System.out.println("Khong phai tep thuong: " + file);
            return;
        }

        String fileName = file.getFileName().toString();
        if (fileName.indexOf('\n') >= 0 || fileName.indexOf('\r') >= 0) {
            System.out.println("Ten tep khong duoc chua xuong dong.");
            return;
        }

        long fileSize = Files.size(file);
        byte[] checksum = ChecksumUtil.sha256(file);
        String checksumHex = ChecksumUtil.toHex(checksum);
        InetAddress addr = InetAddress.getByName(host);

        System.out.println("[UDP SW Sender] Gui tep " + file + " (" + fileSize + " byte) toi "
                + host + ":" + port);
        System.out.println("[UDP SW Sender] Magic: " + AppConfig.MAGIC
                + " | chunk: " + AppConfig.CHUNK_SIZE + " byte | timeout: " + timeoutMs
                + " ms | so lan gui lai toi da: " + AppConfig.MAX_RETRIES);
        System.out.println("[UDP SW Sender] SHA-256: " + checksumHex);

        Stats stats = new Stats();
        Path eventsPath = Paths.get(eventsArg);
        if (eventsPath.getParent() != null) {
            Files.createDirectories(eventsPath.getParent());
        }

        try (DatagramSocket socket = new DatagramSocket();
             PrintWriter events = new PrintWriter(Files.newBufferedWriter(
                     eventsPath, StandardOpenOption.CREATE,
                     StandardOpenOption.TRUNCATE_EXISTING))) {

            socket.setSoTimeout(timeoutMs);
            events.println(EVENT_HEADER);

            long startNs = System.nanoTime();

            // Goi 0: metadata ten tep + kich thuoc.
            byte[] meta = (fileName + "\n" + fileSize).getBytes(StandardCharsets.UTF_8);
            sendAndWait(socket, addr, port, 0, Protocol.TYPE_DATA, meta, events, stats);

            // Goi 1..N: du lieu tep.
            int seq = 1;
            long sentBytes = 0;
            int lastPercent = -1;
            try (InputStream fileIn = new BufferedInputStream(Files.newInputStream(file))) {
                byte[] buffer = new byte[AppConfig.CHUNK_SIZE];
                int read;
                while ((read = fileIn.read(buffer)) != -1) {
                    sendAndWait(socket, addr, port, seq, Protocol.TYPE_DATA,
                            slice(buffer, read), events, stats);
                    seq++;
                    sentBytes += read;

                    int percent = fileSize == 0 ? 100 : (int) (sentBytes * 100 / fileSize);
                    if (percent >= lastPercent + 10 || percent == 100) {
                        System.out.printf(Locale.ROOT, "[UDP SW Sender] Tien do: %d%%%n", percent);
                        lastPercent = percent;
                    }
                }
                if (sentBytes != fileSize) {
                    throw new IOException("Kich thuoc tep thay doi khi dang gui: "
                            + sentBytes + " != " + fileSize);
                }
            }

            // FIN: gui kem SHA-256. Nhan ACK FIN nghia la ben nhan da kiem tra xong.
            sendAndWait(socket, addr, port, seq, Protocol.TYPE_FIN, checksum, events, stats);
            long dataPackets = seq - 1;

            long elapsedNs = System.nanoTime() - startNs;
            double elapsedMs = elapsedNs / 1_000_000.0;
            double elapsedSec = Math.max(elapsedNs / 1_000_000_000.0, 1e-9);
            double mbPerSec = (fileSize / 1048576.0) / elapsedSec;
            double mbps = (fileSize * 8.0 / 1_000_000.0) / elapsedSec;

            System.out.printf(Locale.ROOT,
                    "[UDP SW Sender] Hoan tat: %d byte trong %.1f ms | %.2f MB/s | %.2f Mbps%n",
                    fileSize, elapsedMs, mbPerSec, mbps);
            System.out.println("[UDP SW Sender] So goi DATA: " + dataPackets
                    + " | goi gui lai: " + stats.retransmissions
                    + " | lan timeout: " + stats.timeouts
                    + " | ACK sai magic: " + stats.invalidMagic);
            System.out.println("[UDP SW Sender] Ben nhan da xac nhan ACK FIN. Thanh cong.");
            System.out.println("[UDP SW Sender] Log su kien ACK/TIMEOUT: " + eventsPath);

            if (csvArg != null && !csvArg.isBlank()) {
                writeMeasurement(Paths.get(csvArg), lossPercent, fileName, fileSize,
                        elapsedMs, mbPerSec, mbps, "OK", checksumHex);
                System.out.println("[UDP SW Sender] Da ghi so lieu: " + Paths.get(csvArg));
            }
        }
    }

    // Gui mot goi va cho ACK dung seq. Timeout thi gui lai, toi da MAX_RETRIES lan.
    private static void sendAndWait(DatagramSocket socket, InetAddress addr, int port,
            int seq, byte type, byte[] payload, PrintWriter events, Stats stats) throws IOException {
        byte[] packet = Protocol.makePacket(seq, type, payload, 0, payload.length);
        byte[] ackBuf = new byte[Protocol.headerSize() + 16];

        for (int attempt = 1; attempt <= AppConfig.MAX_RETRIES; attempt++) {
            if (attempt > 1) {
                stats.retransmissions++;
            }
            long sentNs = System.nanoTime();
            socket.send(new DatagramPacket(packet, packet.length, addr, port));

            try {
                while (true) {
                    DatagramPacket reply = new DatagramPacket(ackBuf, ackBuf.length);
                    socket.receive(reply);
                    if (!Protocol.hasValidMagic(ackBuf)) {
                        stats.invalidMagic++;
                        logEvent(events, seq, "ACK_INVALID_MAGIC", attempt, -1);
                        continue;
                    }
                    if (reply.getLength() < Protocol.headerSize()) {
                        continue;
                    }
                    ByteBuffer bb = ByteBuffer.wrap(ackBuf, 0, reply.getLength());
                    bb.position(AppConfig.MAGIC_SIZE);
                    int ackSeq = bb.getInt();
                    byte ackType = bb.get();
                    bb.getInt();
                    if (ackType == Protocol.TYPE_ACK && ackSeq == seq) {
                        double rttMs = (System.nanoTime() - sentNs) / 1_000_000.0;
                        logEvent(events, seq, attempt > 1 ? "RETX_ACK" : "ACK", attempt, rttMs);
                        return;
                    }
                    // ACK cu hoac ACK sai so thu tu: bo qua, cho tiep.
                }
            } catch (SocketTimeoutException e) {
                stats.timeouts++;
                logEvent(events, seq, "TIMEOUT", attempt, -1);
                System.out.println("[UDP SW Sender] Timeout seq=" + seq
                        + " (lan " + attempt + "), gui lai.");
            }
        }
        throw new IOException("Khong nhan duoc ACK cho goi seq=" + seq
                + " sau " + AppConfig.MAX_RETRIES + " lan gui.");
    }

    private static void logEvent(PrintWriter events, int seq, String event, int attempt, double rttMs) {
        String rtt = rttMs < 0 ? "" : String.format(Locale.ROOT, "%.3f", rttMs);
        events.println(OffsetDateTime.now() + "," + seq + "," + event + "," + attempt + "," + rtt);
        events.flush();
    }

    private static byte[] slice(byte[] buffer, int length) {
        byte[] copy = new byte[length];
        System.arraycopy(buffer, 0, copy, 0, length);
        return copy;
    }

    private static void writeMeasurement(Path csvPath, int lossPercent, String fileName,
            long bytes, double elapsedMs, double mbPerSec, double mbps,
            String status, String sha256) throws IOException {
        MeasurementLogger logger = new MeasurementLogger(csvPath);
        if (Files.size(csvPath) == 0) {
            logger.append(CSV_HEADER);
        }
        String row = String.join(",",
                csvField(OffsetDateTime.now().toString()),
                csvField("udp-sw"),
                String.valueOf(lossPercent),
                csvField(fileName),
                String.valueOf(bytes),
                String.format(Locale.ROOT, "%.1f", elapsedMs),
                String.format(Locale.ROOT, "%.2f", mbPerSec),
                String.format(Locale.ROOT, "%.2f", mbps),
                csvField(status),
                csvField(sha256));
        logger.append(row);
    }

    private static String csvField(String value) {
        String v = value == null ? "" : value;
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }
}
