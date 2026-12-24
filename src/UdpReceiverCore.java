import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.SocketAddress;
import java.net.SocketTimeoutException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

// Phan nhan dung chung cho UDP stop-and-wait va UDP Go-Back-N.
final class UdpReceiverCore {

    private static final int RECEIVE_BUFFER =
            Protocol.headerSize() + AppConfig.CHUNK_SIZE + 8192;

    // Voi --once, cho them mot chut de tra loi FIN trung khi ACK FIN bi mat.
    private static final int ONCE_FIN_GRACE_MS = 3_000;

    private UdpReceiverCore() {
    }

    static void run(String[] args, boolean goBackN) throws IOException {
        String label = goBackN ? "UDP GBN Receiver" : "UDP SW Receiver";
        int port = Main.getIntArg(args, "--port", AppConfig.UDP_PORT);
        Path outDir = Paths.get(Main.getStringArg(args, "--out", "received"));
        double simulateLossPercent = Main.getDoubleArg(args, "--simulate-loss", 0.0);
        boolean once = Main.hasFlag(args, "--once");
        if (simulateLossPercent < 0.0 || simulateLossPercent >= 100.0) {
            throw new IllegalArgumentException("--simulate-loss phai trong khoang 0..99.99");
        }
        Files.createDirectories(outDir);

        System.out.println("[" + label + "] Lang nghe cong UDP " + port);
        System.out.println("[" + label + "] Thu muc nhan: " + outDir.toAbsolutePath());
        System.out.printf(Locale.ROOT, "[%s] Cong tac gia lap mat goi: %.2f%%%n",
                label, simulateLossPercent);
        if (simulateLossPercent > 0) {
            System.out.println("[" + label + "] LUU Y: mat goi dang duoc gia lap trong ung dung (chi de kiem thu).");
        }

        double dropRate = simulateLossPercent / 100.0;
        byte[] buffer = new byte[RECEIVE_BUFFER];

        try (DatagramSocket socket = new DatagramSocket(port)) {
            socket.setReceiveBufferSize(Math.max(socket.getReceiveBufferSize(), 4 * 1024 * 1024));
            System.out.println("[" + label + "] San sang. Cho goi tin...");

            DatagramPacket datagram = new DatagramPacket(buffer, buffer.length);
            Session session = null;
            SocketAddress lastFinalPeer = null;
            int lastFinalSeq = -1;
            byte[] lastFinalAckPayload = null;

            while (true) {
                datagram.setLength(buffer.length);
                socket.receive(datagram);

                SocketAddress peer = datagram.getSocketAddress();
                UdpPacket packet = UdpPacket.parse(datagram.getData(),
                        datagram.getOffset(), datagram.getLength());
                if (packet == null) {
                    System.out.println("[" + label + "] Bo qua goi sai dinh danh/dinh dang tu "
                            + peer + " (" + datagram.getLength() + " byte)");
                    continue;
                }
                if (packet.type == Protocol.TYPE_ACK) {
                    continue;
                }

                // Neu doi sender khac thi huy phien cu de nhan phien moi.
                if (session != null && !session.peer.equals(peer)) {
                    if (packet.type == Protocol.TYPE_META) {
                        session.abort();
                        session = null;
                    } else {
                        continue;
                    }
                }

                // META trung lap (ACK META bi mat): gui lai ACK, khong tao phien moi.
                if (session != null && packet.type == Protocol.TYPE_META) {
                    sendAck(socket, peer, Protocol.META_SEQ, new byte[0]);
                    continue;
                }

                // Gia lap mat goi o phia nhan: bo goi va khong gui ACK.
                if (dropRate > 0 && ThreadLocalRandom.current().nextDouble() < dropRate) {
                    if (session != null) {
                        session.offered++;
                        session.dropped++;
                        session.printDrop(label);
                    }
                    continue;
                }

                if (packet.type == Protocol.TYPE_META) {
                    Protocol.FileMeta meta;
                    try {
                        meta = Protocol.decodeMeta(packet.payload);
                    } catch (IOException e) {
                        System.out.println("[" + label + "] Bo qua META khong hop le tu "
                                + peer + ": " + e.getMessage());
                        continue;
                    }
                    if (!FileUtil.isSafeFileName(meta.fileName())) {
                        System.out.println("[" + label + "] Tu choi META: ten tep khong hop le.");
                        continue;
                    }
                    try {
                        session = new Session(peer, meta, outDir);
                    } catch (IOException e) {
                        System.out.println("[" + label + "] Khong tao duoc tep tam: " + e.getMessage());
                        continue;
                    }
                    lastFinalPeer = null;
                    lastFinalAckPayload = null;
                    sendAck(socket, peer, Protocol.META_SEQ, new byte[0]);
                    System.out.println("[" + label + "] Bat dau nhan " + meta.fileName()
                            + " (" + meta.fileSize() + " byte) tu " + peer);
                    System.out.println("[" + label + "] SHA-256 mong doi: "
                            + ChecksumUtil.toHex(meta.sha256()));
                    continue;
                }

                if (session == null) {
                    // ACK FIN bi mat: sender gui lai FIN, ta gui lai ACK da luu.
                    if (packet.type == Protocol.TYPE_FIN && lastFinalAckPayload != null
                            && packet.seq == lastFinalSeq && peer.equals(lastFinalPeer)) {
                        sendAck(socket, peer, packet.seq, lastFinalAckPayload);
                        System.out.println("[" + label + "] Gui lai ACK FIN cho FIN trung.");
                    }
                    // DATA/FIN den truoc META (hoac khong thuoc phien nao): bo qua.
                    continue;
                }

                session.offered++;

                if (packet.type == Protocol.TYPE_DATA) {
                    handleData(socket, peer, packet, session, goBackN, label);
                } else if (packet.type == Protocol.TYPE_FIN) {
                    byte[] finalAck = handleFin(socket, peer, packet, session, goBackN, label);
                    if (finalAck != null) {
                        lastFinalPeer = peer;
                        lastFinalSeq = packet.seq;
                        lastFinalAckPayload = finalAck;
                        session = null;
                        if (once) {
                            waitForFinalAckRetries(socket, buffer, peer, packet.seq,
                                    finalAck, label);
                            return;
                        }
                    }
                }
            }
        }
    }

    private static void handleData(DatagramSocket socket, SocketAddress peer, UdpPacket packet,
            Session session, boolean goBackN, String label) throws IOException {
        if (packet.seq == session.nextExpected) {
            if (session.totalBytes + packet.payload.length > session.meta.fileSize()) {
                // Du lieu vuot kich thuoc da khai bao: bo qua goi nay.
                return;
            }
            session.out.write(packet.payload);
            session.totalBytes += packet.payload.length;
            session.nextExpected++;
            sendAck(socket, peer, session.nextExpected - 1, new byte[0]);

            int percent = session.meta.fileSize() == 0 ? 100
                    : (int) (session.totalBytes * 100 / session.meta.fileSize());
            if (percent >= session.lastPercent + 10 || percent == 100) {
                System.out.printf(Locale.ROOT, "[%s] Tien do: %d%%%n", label, percent);
                session.lastPercent = percent;
            }
        } else if (packet.seq < session.nextExpected) {
            // Goi trung: khong ghi lai, chi ACK lai goi cuoi da nhan dung thu tu.
            sendAck(socket, peer, session.nextExpected - 1, new byte[0]);
        } else {
            // Goi den som (out-of-order).
            if (goBackN) {
                // Go-Back-N: loai bo goi sai thu tu, ACK cho goi cuoi da nhan dung thu tu.
                sendAck(socket, peer, session.nextExpected - 1, new byte[0]);
            }
            // Stop-and-wait: bo qua goi sai thu tu.
        }
    }

    private static byte[] handleFin(DatagramSocket socket, SocketAddress peer, UdpPacket packet,
            Session session, boolean goBackN, String label) throws IOException {
        if (packet.seq != session.nextExpected) {
            if (goBackN) {
                sendAck(socket, peer, session.nextExpected - 1, new byte[0]);
            }
            return null;
        }

        session.closeOut();
        long dropped = session.dropped;
        long offered = session.offered;
        long elapsedNs = System.nanoTime() - session.startNs;

        try {
            if (session.totalBytes != session.meta.fileSize()) {
                throw new IOException("Kich thuoc khong khop: nhan " + session.totalBytes
                        + " byte, mong doi " + session.meta.fileSize() + " byte");
            }
            byte[] actualSha = ChecksumUtil.sha256(session.temp);
            String actualHex = ChecksumUtil.toHex(actualSha);
            if (!MessageDigest.isEqual(session.meta.sha256(), actualSha)) {
                throw new IOException("Checksum mismatch");
            }

            Files.move(session.temp, session.target, StandardCopyOption.REPLACE_EXISTING);
            session.moved = true;
            byte[] ackPayload = Protocol.encodeFinalStatus(true, dropped, offered, "");
            sendAck(socket, peer, packet.seq, ackPayload);

            double elapsedMs = elapsedNs / 1_000_000.0;
            double elapsedSec = Math.max(elapsedNs / 1_000_000_000.0, 1e-9);
            double mbPerSec = (session.meta.fileSize() / 1048576.0) / elapsedSec;
            double mbps = (session.meta.fileSize() * 8.0 / 1_000_000.0) / elapsedSec;
            double lossPercent = offered <= 0 ? 0.0 : 100.0 * dropped / offered;

            System.out.printf(Locale.ROOT,
                    "[%s] Da nhan %s: %d byte trong %.1f ms | %.2f MB/s | %.2f Mbps%n",
                    label, session.meta.fileName(), session.meta.fileSize(),
                    elapsedMs, mbPerSec, mbps);
            System.out.println("[" + label + "] SHA-256: " + actualHex + " (khop)");
            System.out.printf(Locale.ROOT,
                    "[%s] Mat goi gia lap: %d / %d goi (%.2f%%)%n",
                    label, dropped, offered, lossPercent);
            System.out.println("[" + label + "] Da luu: " + session.target.toAbsolutePath());
            return ackPayload;
        } catch (IOException e) {
            byte[] ackPayload = Protocol.encodeFinalStatus(false, dropped, offered, e.getMessage());
            try {
                sendAck(socket, peer, packet.seq, ackPayload);
            } catch (IOException ignored) {
            }
            System.out.println("[" + label + "] THAT BAI: " + e.getMessage());
            session.abort();
            return ackPayload;
        }
    }

    // Voi --once: o lai mot thoi gian ngan de khong mat phan hoi khi ACK FIN bi mat.
    private static void waitForFinalAckRetries(DatagramSocket socket, byte[] buffer,
            SocketAddress peer, int finSeq, byte[] ackPayload, String label) throws IOException {
        long deadlineNs = System.nanoTime() + ONCE_FIN_GRACE_MS * 1_000_000L;
        while (true) {
            long remainingMs = (deadlineNs - System.nanoTime()) / 1_000_000L;
            if (remainingMs <= 0) {
                return;
            }
            socket.setSoTimeout((int) Math.max(1L, remainingMs));
            DatagramPacket datagram = new DatagramPacket(buffer, buffer.length);
            try {
                socket.receive(datagram);
            } catch (SocketTimeoutException e) {
                return;
            }
            UdpPacket packet = UdpPacket.parse(datagram.getData(),
                    datagram.getOffset(), datagram.getLength());
            if (packet != null && packet.type == Protocol.TYPE_FIN && packet.seq == finSeq
                    && peer.equals(datagram.getSocketAddress())) {
                sendAck(socket, peer, finSeq, ackPayload);
                System.out.println("[" + label + "] Gui lai ACK FIN cho FIN trung.");
            }
        }
    }

    private static void sendAck(DatagramSocket socket, SocketAddress peer, int seq, byte[] payload)
            throws IOException {
        byte[] bytes = new UdpPacket(seq, Protocol.TYPE_ACK, payload).toBytes();
        socket.send(new DatagramPacket(bytes, bytes.length, peer));
    }

    private static final class Session {
        final SocketAddress peer;
        final Protocol.FileMeta meta;
        final Path temp;
        final Path target;
        final OutputStream out;
        final long startNs = System.nanoTime();

        long totalBytes;
        int nextExpected;
        int lastPercent = -1;
        long offered;
        long dropped;
        boolean moved;
        boolean outClosed;

        Session(SocketAddress peer, Protocol.FileMeta meta, Path outDir) throws IOException {
            this.peer = peer;
            this.meta = meta;
            this.target = outDir.resolve(meta.fileName());
            this.temp = Files.createTempFile(outDir, "udp-", ".part");
            try {
                this.out = new BufferedOutputStream(Files.newOutputStream(temp));
            } catch (IOException e) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                }
                throw e;
            }
        }

        void printDrop(String label) {
            if (dropped <= 5 || dropped % 1000 == 0) {
                System.out.println("[" + label + "] Gia lap mat goi #" + dropped
                        + " (goi thu " + offered + ")");
            }
        }

        void closeOut() throws IOException {
            if (!outClosed) {
                out.close();
                outClosed = true;
            }
        }

        void abort() {
            try {
                closeOut();
            } catch (IOException ignored) {
            }
            if (!moved) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                }
            }
        }
    }
}
