import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;

// Nhom 02 - cai dat UDP stop-and-wait.
// Co che: gui 1 goi, cho ACK, timeout thi gui lai.
public class UdpStopAndWaitSender {

    public static void run(String[] args) throws IOException {
        String host = Main.getStringArg(args, "--host", "localhost");
        int port = Main.getIntArg(args, "--port", AppConfig.UDP_PORT);
        Path file = Paths.get(Main.getStringArg(args, "--file", "testdata/test50mb.bin"));
        int lossPercent = Main.getIntArg(args, "--loss", 0);
        String csvArg = Main.getStringArg(args, "--csv", "docs/measurements.csv");
        int timeoutMs = Main.getIntArg(args, "--timeout", AppConfig.TIMEOUT_MS);
        if (timeoutMs <= 0) {
            throw new IllegalArgumentException("--timeout phai lon hon 0");
        }
        FileUtil.validateFile(file);

        String fileName = file.getFileName().toString();
        if (!FileUtil.isSafeFileName(fileName)) {
            throw new IllegalArgumentException("Ten tep khong hop le");
        }

        InetAddress address = InetAddress.getByName(host);
        InetSocketAddress target = new InetSocketAddress(address, port);
        long fileSize = Files.size(file);
        byte[] checksum = ChecksumUtil.sha256(file);
        String shaHex = ChecksumUtil.toHex(checksum);
        long packetCountLong = (fileSize + AppConfig.CHUNK_SIZE - 1) / AppConfig.CHUNK_SIZE;
        if (packetCountLong > Integer.MAX_VALUE - 1) {
            throw new IOException("Tep qua lon cho so thu tu int");
        }
        int totalPackets = (int) packetCountLong;

        System.out.println("[UDP SW Sender] Gui " + file + " (" + fileSize + " byte)");
        System.out.println("[UDP SW Sender] Server: " + host + " (" + address.getHostAddress()
                + "):" + port + " | Timeout: " + timeoutMs + " ms");
        System.out.println("[UDP SW Sender] SHA-256: " + shaHex);

        long[] retransmissions = {0};

        try (DatagramSocket socket = new DatagramSocket()) {
            socket.connect(target);
            socket.setSoTimeout(timeoutMs);
            long startNs = System.nanoTime();

            UdpTransfer.sendMetaAndWaitAck(socket, target, fileName, fileSize,
                    checksum, timeoutMs, retransmissions);

            try (InputStream in = new BufferedInputStream(Files.newInputStream(file))) {
                int seq = 0;
                long sentBytes = 0;
                int lastPercent = -1;
                while (true) {
                    byte[] chunk = in.readNBytes(AppConfig.CHUNK_SIZE);
                    if (chunk.length == 0) {
                        break;
                    }
                    UdpPacket data = new UdpPacket(seq, Protocol.TYPE_DATA, chunk);
                    UdpTransfer.sendAndWaitAck(socket, target, data, seq,
                            timeoutMs, retransmissions);
                    sentBytes += chunk.length;
                    seq++;

                    int percent = fileSize == 0 ? 100 : (int) (sentBytes * 100 / fileSize);
                    if (percent >= lastPercent + 10 || percent == 100) {
                        System.out.printf(Locale.ROOT,
                                "[UDP SW Sender] Tien do: %d%%%n", percent);
                        lastPercent = percent;
                    }
                }
                if (seq != totalPackets) {
                    throw new IOException("So goi da gui khong khop: " + seq
                            + " != " + totalPackets);
                }
            }

            Protocol.FinalStatus finalStatus = UdpTransfer.sendFinAndWaitAck(
                    socket, target, totalPackets, timeoutMs, retransmissions);
            long elapsedNs = System.nanoTime() - startNs;
            double elapsedMs = elapsedNs / 1_000_000.0;
            double elapsedSec = Math.max(elapsedNs / 1_000_000_000.0, 1e-9);
            double mbPerSec = (fileSize / 1048576.0) / elapsedSec;
            double mbps = (fileSize * 8.0 / 1_000_000.0) / elapsedSec;

            String actualLoss = null;
            if (finalStatus.offered() > 0
                    && (lossPercent == 0 || finalStatus.dropped() > 0)) {
                actualLoss = String.format(Locale.ROOT, "%.2f",
                        finalStatus.actualLossPercent());
            }

            System.out.println("[UDP SW Sender] Phan hoi FIN: "
                    + (finalStatus.ok() ? "OK" : "FAIL " + finalStatus.message()));
            System.out.printf(Locale.ROOT,
                    "[UDP SW Sender] Ket qua: %d byte trong %.1f ms | %.2f MB/s | %.2f Mbps%n",
                    fileSize, elapsedMs, mbPerSec, mbps);
            System.out.println("[UDP SW Sender] So lan gui lai: " + retransmissions[0]
                    + (actualLoss == null ? "" : " | mat goi thuc te (sim): " + actualLoss + "%"));

            if (csvArg != null && !csvArg.isBlank() && finalStatus.ok()) {
                MeasurementLogger.appendMeasurement(Paths.get(csvArg), "udp-sw", lossPercent,
                        fileName, fileSize, elapsedMs, mbPerSec, mbps,
                        String.valueOf(retransmissions[0]), String.valueOf(totalPackets),
                        actualLoss, "1", finalStatus.ok() ? "OK" : "FAIL", shaHex);
                System.out.println("[UDP SW Sender] Da ghi so lieu: " + Paths.get(csvArg));
            }

            if (!finalStatus.ok()) {
                throw new IOException("Receiver bao FAIL: " + finalStatus.message());
            }
        }
    }
}
