import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Random;

// THANH VIEN 2: cai dat nhan UDP stop-and-wait va loai goi trung.
//
// - Nhan DATA seq 0 (metadata ten tep + kich thuoc) de bat dau mot lan truyen.
// - Nhan DATA seq dung voi so thu tu mong doi: ghi file, gui ACK.
// - Goi trung (seq < mong doi): bo qua du lieu, gui lai ACK (ACK cu bi mat).
// - Nhan FIN: kiem tra SHA-256, ghi file hoan chinh, gui ACK FIN.
// - Goi sai magic: bo qua va ghi log.
// - Tuy chon --drop <phan tram>: gia lap mat goi ngay trong ung dung de kiem thu
//   co che gui lai. Khi do so lieu chinh thuc phai dung clumsy o tang mang.
public class UdpStopAndWaitReceiver {

    public static void run(String[] args) throws IOException {
        int port = Main.getIntArg(args, "--port", AppConfig.UDP_PORT);
        Path outDir = Paths.get(Main.getStringArg(args, "--out", "received"));
        int dropPercent = Main.getIntArg(args, "--drop", 0);
        double dropRate = Math.max(0, Math.min(100, dropPercent)) / 100.0;
        Files.createDirectories(outDir);

        System.out.println("[UDP SW Receiver] Lang nghe cong " + port);
        System.out.println("[UDP SW Receiver] Thu muc nhan: " + outDir.toAbsolutePath());
        System.out.println("[UDP SW Receiver] Magic: " + AppConfig.MAGIC
                + " | gia lap mat goi trong app: " + dropPercent + "%");
        System.out.println("[UDP SW Receiver] San sang. Cho goi tin...");

        Random random = new Random();
        byte[] buf = new byte[Protocol.headerSize() + AppConfig.CHUNK_SIZE];

        try (DatagramSocket socket = new DatagramSocket(port)) {
            boolean active = false;
            int expectedSeq = 1;
            int lastFinSeq = -1;
            String fileName = null;
            long declaredSize = 0;
            long bytesReceived = 0;
            long packets = 0;
            long duplicates = 0;
            long invalidMagic = 0;
            long dropped = 0;
            long startedNs = 0;
            int lastPercent = -1;
            Path temp = null;

            try {
                while (true) {
                    DatagramPacket packet = new DatagramPacket(buf, buf.length);
                    socket.receive(packet);

                    if (!Protocol.hasValidMagic(buf)) {
                        invalidMagic++;
                        System.out.println("[UDP SW Receiver] Bo qua goi sai magic tu "
                                + packet.getSocketAddress());
                        continue;
                    }
                    if (packet.getLength() < Protocol.headerSize()) {
                        continue;
                    }

                    ByteBuffer bb = ByteBuffer.wrap(buf, 0, packet.getLength());
                    bb.position(AppConfig.MAGIC_SIZE);
                    int seq = bb.getInt();
                    byte type = bb.get();
                    int length = bb.getInt();
                    int payloadLen = packet.getLength() - Protocol.headerSize();
                    if (length < 0 || length != payloadLen) {
                        System.out.println("[UDP SW Receiver] Bo qua goi sai do dai seq=" + seq);
                        continue;
                    }
                    int dataOffset = Protocol.headerSize();
                    if (type == Protocol.TYPE_ACK) {
                        continue;
                    }

                    if (dropRate > 0 && random.nextDouble() < dropRate) {
                        dropped++;
                        System.out.println("[UDP SW Receiver] (mat goi gia lap) bo goi seq="
                                + seq + " type=" + type);
                        continue;
                    }

                    // Bat dau lan truyen moi: DATA seq 0 -> metadata.
                    if (type == Protocol.TYPE_DATA && seq == 0 && !active) {
                        String meta = new String(buf, dataOffset, length, StandardCharsets.UTF_8);
                        int nl = meta.indexOf('\n');
                        String name = nl < 0 ? null : meta.substring(0, nl);
                        long size;
                        try {
                            size = nl < 0 ? -1 : Long.parseLong(meta.substring(nl + 1));
                        } catch (NumberFormatException e) {
                            size = -1;
                        }
                        if (!isSafeFileName(name) || size < 0) {
                            System.out.println("[UDP SW Receiver] Tu choi metadata khong hop le.");
                            continue;
                        }
                        fileName = name;
                        declaredSize = size;
                        temp = Files.createTempFile(outDir, "udp-sw-", ".part");
                        bytesReceived = 0;
                        packets = 0;
                        lastPercent = -1;
                        expectedSeq = 1;
                        startedNs = System.nanoTime();
                        active = true;
                        sendAck(socket, packet, 0);
                        System.out.println("[UDP SW Receiver] Bat dau nhan " + fileName
                                + " (" + declaredSize + " byte) tu " + packet.getSocketAddress());
                        continue;
                    }

                    if (type == Protocol.TYPE_DATA) {
                        if (!active) {
                            continue;
                        }
                        if (seq == expectedSeq) {
                            try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(
                                    temp, StandardOpenOption.APPEND))) {
                                out.write(buf, dataOffset, length);
                            }
                            bytesReceived += length;
                            packets++;
                            sendAck(socket, packet, seq);
                            expectedSeq++;

                            int percent = declaredSize == 0 ? 100
                                    : (int) (bytesReceived * 100 / declaredSize);
                            if (percent >= lastPercent + 10 || percent == 100) {
                                System.out.printf(Locale.ROOT,
                                        "[UDP SW Receiver] Tien do: %d%%%n", percent);
                                lastPercent = percent;
                            }
                        } else if (seq < expectedSeq) {
                            duplicates++;
                            sendAck(socket, packet, seq);
                            System.out.println("[UDP SW Receiver] Goi trung seq=" + seq
                                    + " -> bo du lieu, gui lai ACK.");
                        }
                        // seq > expectedSeq: bo qua (stop-and-wait khong nhan goi vuot thu tu).
                        continue;
                    }

                    if (type == Protocol.TYPE_FIN) {
                        if (!active) {
                            if (seq == lastFinSeq) {
                                sendAck(socket, packet, seq);
                                System.out.println("[UDP SW Receiver] ACK FIN bi mat -> ACK lai seq="
                                        + seq);
                            }
                            continue;
                        }
                        if (seq < expectedSeq) {
                            duplicates++;
                            sendAck(socket, packet, seq);
                            System.out.println("[UDP SW Receiver] FIN trung seq=" + seq
                                    + " -> gui lai ACK.");
                            continue;
                        }
                        if (seq > expectedSeq) {
                            continue;
                        }
                        // seq == expectedSeq: kiem tra checksum truoc khi ACK.
                        byte[] expected = new byte[length];
                        System.arraycopy(buf, dataOffset, expected, 0, length);
                        byte[] actual = ChecksumUtil.sha256(temp);
                        String actualHex = ChecksumUtil.toHex(actual);
                        if (!MessageDigest.isEqual(expected, actual)) {
                            System.out.println("[UDP SW Receiver] Checksum KHONG khop."
                                    + " Khong ACK FIN, cho ben gui gui lai.");
                            System.out.println("[UDP SW Receiver] Gui : "
                                    + ChecksumUtil.toHex(expected));
                            System.out.println("[UDP SW Receiver] Nhan: " + actualHex);
                            continue;
                        }

                        Path target = outDir.resolve(fileName);
                        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
                        temp = null;
                        sendAck(socket, packet, seq);
                        lastFinSeq = seq;
                        active = false;

                        long elapsedNs = System.nanoTime() - startedNs;
                        double elapsedMs = elapsedNs / 1_000_000.0;
                        double elapsedSec = Math.max(elapsedNs / 1_000_000_000.0, 1e-9);
                        double mbPerSec = (bytesReceived / 1048576.0) / elapsedSec;
                        double mbps = (bytesReceived * 8.0 / 1_000_000.0) / elapsedSec;

                        System.out.printf(Locale.ROOT,
                                "[UDP SW Receiver] Da nhan %s: %d byte trong %.1f ms | %.2f MB/s | %.2f Mbps%n",
                                fileName, bytesReceived, elapsedMs, mbPerSec, mbps);
                        System.out.println("[UDP SW Receiver] Goi DATA nhan: " + packets
                                + " | goi trung: " + duplicates
                                + " | mat gia lap: " + dropped
                                + " | sai magic: " + invalidMagic);
                        System.out.println("[UDP SW Receiver] SHA-256: " + actualHex + " (khop)");
                        System.out.println("[UDP SW Receiver] Da luu: " + target.toAbsolutePath());
                    }
                }
            } finally {
                if (temp != null) {
                    try {
                        Files.deleteIfExists(temp);
                    } catch (IOException ignored) {
                    }
                }
            }
        }
    }

    private static void sendAck(DatagramSocket socket, DatagramPacket request, int seq)
            throws IOException {
        byte[] ack = Protocol.makePacket(seq, Protocol.TYPE_ACK, null, 0, 0);
        socket.send(new DatagramPacket(ack, ack.length, request.getAddress(), request.getPort()));
    }

    private static boolean isSafeFileName(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return false;
        }
        if (fileName.equals(".") || fileName.equals("..")) {
            return false;
        }
        if (fileName.indexOf('/') >= 0 || fileName.indexOf('\\') >= 0) {
            return false;
        }
        return fileName.indexOf('\0') < 0;
    }
}
