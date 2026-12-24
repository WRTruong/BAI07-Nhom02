import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// Nhom 02 - cai dat UDP sliding window Go-Back-N (yeu cau nang cao).
// Cua so truot co the cau hinh bang --window (mac dinh AppConfig.WINDOW_SIZE).
public class UdpGoBackNSender {

    // So lan timeout lien tiep khong co tien do truoc khi bao loi (Go-Back-N co the
    // phai gui lai ca cua so nhieu lan neu mot goi trong cua so bi mat lap lai).
    private static final int MAX_TIMEOUT_STRIKES = 50;
    private static final int FAST_RETRANSMIT_DUP_ACKS = 3;

    public static void run(String[] args) throws IOException {
        String host = Main.getStringArg(args, "--host", "localhost");
        int port = Main.getIntArg(args, "--port", AppConfig.UDP_PORT);
        Path file = Paths.get(Main.getStringArg(args, "--file", "testdata/test50mb.bin"));
        int lossPercent = Main.getIntArg(args, "--loss", 0);
        String csvArg = Main.getStringArg(args, "--csv", "docs/measurements.csv");
        int timeoutMs = Main.getIntArg(args, "--timeout", AppConfig.TIMEOUT_MS);
        int window = Main.getIntArg(args, "--window", AppConfig.WINDOW_SIZE);
        if (timeoutMs <= 0) {
            throw new IllegalArgumentException("--timeout phai lon hon 0");
        }
        if (window < 1 || window > 4096) {
            throw new IllegalArgumentException("--window phai trong khoang 1..4096");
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
        List<byte[]> chunks = readChunks(file);
        int totalPackets = chunks.size();

        System.out.println("[UDP GBN Sender] Gui " + file + " (" + fileSize + " byte)");
        System.out.println("[UDP GBN Sender] Server: " + host + " (" + address.getHostAddress()
                + "):" + port + " | Window: " + window + " | Timeout: " + timeoutMs + " ms");
        System.out.println("[UDP GBN Sender] SHA-256: " + shaHex);

        long[] retransmissions = {0};

        try (DatagramSocket socket = new DatagramSocket()) {
            socket.connect(target);
            socket.setSoTimeout(timeoutMs);
            long startNs = System.nanoTime();

            UdpTransfer.sendMetaAndWaitAck(socket, target, fileName, fileSize,
                    checksum, timeoutMs, retransmissions);

            int base = 0;
            int nextSeq = 0;
            int timeoutStrikes = 0;
            int dupAcks = 0;
            boolean retransmittedForBase = false;
            int lastPercent = -1;
            long timeoutNs = timeoutMs * 1_000_000L;
            long timerStartNs = System.nanoTime();
            byte[] ackBuffer = new byte[Protocol.headerSize() + 4096];
            DatagramPacket ackDatagram = new DatagramPacket(ackBuffer, ackBuffer.length);

            while (base < totalPackets) {
                // Gui cac goi moi trong cua so [base, base + window).
                while (nextSeq < totalPackets && nextSeq < base + window) {
                    UdpTransfer.send(socket, new UdpPacket(nextSeq, Protocol.TYPE_DATA,
                            chunks.get(nextSeq)), target);
                    if (nextSeq == base) {
                        timerStartNs = System.nanoTime();
                    }
                    nextSeq++;
                }

                long remainingNs = timerStartNs + timeoutNs - System.nanoTime();
                if (remainingNs <= 0) {
                    // Go-Back-N: timeout thi gui lai toan bo cac goi chua duoc ACK.
                    retransmitWindow(socket, target, chunks, base, nextSeq, retransmissions);
                    retransmittedForBase = true;
                    dupAcks = 0;
                    timeoutStrikes++;
                    if (timeoutStrikes > MAX_TIMEOUT_STRIKES) {
                        throw new IOException("Qua so lan timeout lien tiep (base=" + base + ")");
                    }
                    timerStartNs = System.nanoTime();
                    continue;
                }

                socket.setSoTimeout((int) Math.max(1L, remainingNs / 1_000_000L));
                try {
                    ackDatagram.setLength(ackBuffer.length);
                    socket.receive(ackDatagram);
                } catch (SocketTimeoutException e) {
                    continue;
                }

                UdpPacket ack = UdpPacket.parse(ackDatagram.getData(),
                        ackDatagram.getOffset(), ackDatagram.getLength());
                if (ack == null || ack.type != Protocol.TYPE_ACK) {
                    continue;
                }

                if (ack.seq >= base && ack.seq < totalPackets) {
                    // ACK luy tien: moi goi <= ack.seq da duoc nhan dung thu tu.
                    base = ack.seq + 1;
                    dupAcks = 0;
                    retransmittedForBase = false;
                    timeoutStrikes = 0;
                    timerStartNs = System.nanoTime();

                    int percent = (int) ((long) base * 100 / totalPackets);
                    if (percent >= lastPercent + 10 || percent == 100) {
                        System.out.printf(Locale.ROOT,
                                "[UDP GBN Sender] Tien do: %d%%%n", percent);
                        lastPercent = percent;
                    }
                } else if (ack.seq == base - 1 && !retransmittedForBase) {
                    // ACK trung cho goi ngay truoc base: co the goi base da bi mat.
                    // Chi fast retransmit mot lan cho moi base de tranh bung no goi lai.
                    dupAcks++;
                    if (dupAcks >= FAST_RETRANSMIT_DUP_ACKS && base < nextSeq) {
                        retransmitWindow(socket, target, chunks, base, nextSeq, retransmissions);
                        retransmittedForBase = true;
                        dupAcks = 0;
                        timerStartNs = System.nanoTime();
                    }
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

            System.out.println("[UDP GBN Sender] Phan hoi FIN: "
                    + (finalStatus.ok() ? "OK" : "FAIL " + finalStatus.message()));
            System.out.printf(Locale.ROOT,
                    "[UDP GBN Sender] Ket qua: %d byte trong %.1f ms | %.2f MB/s | %.2f Mbps%n",
                    fileSize, elapsedMs, mbPerSec, mbps);
            System.out.println("[UDP GBN Sender] So lan gui lai: " + retransmissions[0]
                    + (actualLoss == null ? "" : " | mat goi thuc te (sim): " + actualLoss + "%"));

            if (csvArg != null && !csvArg.isBlank() && finalStatus.ok()) {
                MeasurementLogger.appendMeasurement(Paths.get(csvArg), "udp-gbn", lossPercent,
                        fileName, fileSize, elapsedMs, mbPerSec, mbps,
                        String.valueOf(retransmissions[0]), String.valueOf(totalPackets),
                        actualLoss, String.valueOf(window),
                        finalStatus.ok() ? "OK" : "FAIL", shaHex);
                System.out.println("[UDP GBN Sender] Da ghi so lieu: " + Paths.get(csvArg));
            }

            if (!finalStatus.ok()) {
                throw new IOException("Receiver bao FAIL: " + finalStatus.message());
            }
        }
    }

    private static void retransmitWindow(DatagramSocket socket, InetSocketAddress target,
            List<byte[]> chunks, int base, int nextSeq, long[] retransmissions) throws IOException {
        for (int seq = base; seq < nextSeq; seq++) {
            UdpTransfer.send(socket, new UdpPacket(seq, Protocol.TYPE_DATA, chunks.get(seq)), target);
            retransmissions[0]++;
        }
    }

    private static List<byte[]> readChunks(Path file) throws IOException {
        List<byte[]> chunks = new ArrayList<>();
        try (InputStream in = new BufferedInputStream(Files.newInputStream(file))) {
            while (true) {
                byte[] chunk = in.readNBytes(AppConfig.CHUNK_SIZE);
                if (chunk.length == 0) {
                    break;
                }
                chunks.add(chunk);
            }
        }
        return chunks;
    }
}
