import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public class UdpGoBackNSender {

    public static void run(String[] args) throws IOException {
        String host = Main.getStringArg(args, "--host", "127.0.0.1");
        int port = Main.getIntArg(args, "--port", AppConfig.UDP_PORT);
        Path file = Paths.get(
                Main.getStringArg(args, "--file", "testdata/test50mb.bin"));

        if (!Files.isRegularFile(file)) {
            throw new IOException("Khong tim thay file: " + file);
        }

        long startTime = System.currentTimeMillis();
        byte[] fileData = Files.readAllBytes(file);
        byte[] checksum = ChecksumUtil.sha256(file);

        InetAddress address = InetAddress.getByName(host);

        System.out.println("[UDP GBN Sender] Gui tep: " + file);
        System.out.println("[UDP GBN Sender] Kich thuoc: "
                + fileData.length + " bytes");
        System.out.println("[UDP GBN Sender] Cua so: "
                + AppConfig.WINDOW_SIZE);

        // Tao goi so 0 chua ten file va kich thuoc file.
        List<byte[]> packets = new ArrayList<>();
        packets.add(createMetadataPacket(file.getFileName().toString(),
                fileData.length));

        // Tao cac goi DATA, bat dau tu sequence 1.
        int offset = 0;
        int seq = 1;

        while (offset < fileData.length) {
            int length = Math.min(AppConfig.CHUNK_SIZE,
                    fileData.length - offset);

            byte[] chunk = new byte[length];
            System.arraycopy(fileData, offset, chunk, 0, length);

            packets.add(createPacket(seq, Protocol.TYPE_DATA, chunk));
            offset += length;
            seq++;
        }

        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setSoTimeout(AppConfig.TIMEOUT_MS);

            int base = 0;
            int nextSeq = 0;
            int retries = 0;

            // Cua so Go-Back-N.
            Map<Integer, byte[]> window = new TreeMap<>();

            while (base < packets.size()) {

                // Gui goi moi neu cua so con cho trong.
                while (nextSeq < packets.size()
                        && nextSeq < base + AppConfig.WINDOW_SIZE) {

                    byte[] packet = packets.get(nextSeq);
                    window.put(nextSeq, packet);
                    sendPacket(socket, packet, address, port);

                    System.out.println("[SEND] DATA seq=" + nextSeq);
                    nextSeq++;
                }

                try {
                    byte[] ackBuffer = new byte[Protocol.headerSize() + 1];
                    DatagramPacket ackPacket = new DatagramPacket(
                            ackBuffer, ackBuffer.length);

                    socket.receive(ackPacket);

                    int ackSeq = readAckSequence(ackPacket);

                    // ACK tich luy: ackSeq la goi cuoi cung da nhan dung.
                    if (ackSeq >= base && ackSeq < nextSeq) {
                        System.out.println("[ACK] " + ackSeq);

                        base = ackSeq + 1;
                        retries = 0;

                        // Xoa cac goi da duoc xac nhan.
                        

                    } else {
                        System.out.println("[ACK] Bo qua ACK cu/khong hop le: "
                                + ackSeq);
                    }

                } catch (SocketTimeoutException e) {
                    retries++;

                    if (retries > AppConfig.MAX_RETRIES) {
                        throw new IOException(
                                "Qua so lan gui lai toi da. Dung truyen file.");
                    }

                    System.out.println("[TIMEOUT] Gui lai tu seq=" + base
                            + " den seq=" + (nextSeq - 1));

                    // Go-Back-N: gui lai tat ca goi chua duoc ACK.
                    for (Map.Entry<Integer, byte[]> entry : window.entrySet()) {
                        sendPacket(socket, entry.getValue(), address, port);
                        System.out.println("[RESEND] seq=" + entry.getKey());
                    }
                }
            }

            // Tat ca DATA da duoc ACK. Gui FIN kem SHA-256.
            int finSeq = packets.size();
            byte[] finPacket = createPacket(
                    finSeq, Protocol.TYPE_FIN, checksum);

            boolean finished = false;

            for (int attempt = 1;
                    attempt <= AppConfig.MAX_RETRIES && !finished;
                    attempt++) {

                sendPacket(socket, finPacket, address, port);
                System.out.println("[SEND] FIN seq=" + finSeq
                        + ", lan " + attempt);

                try {
                    byte[] ackBuffer = new byte[Protocol.headerSize() + 1];
                    DatagramPacket ackPacket = new DatagramPacket(
                            ackBuffer, ackBuffer.length);

                    socket.receive(ackPacket);

                    int ackSeq = readAckSequence(ackPacket);

                    if (ackSeq == finSeq
                            && ackPacket.getLength() >= Protocol.headerSize() + 1) {

                        byte status = ackPacket.getData()[
                                ackPacket.getOffset() + Protocol.headerSize()];

                        if (status == 1) {
                            finished = true;
                        } else {
                            throw new IOException(
                                    "Receiver bao loi checksum hoac kich thuoc file.");
                        }
                    }

                } catch (SocketTimeoutException e) {
                    System.out.println("[TIMEOUT] Chua nhan ACK FIN.");
                }
            }

            if (!finished) {
                throw new IOException("Khong nhan duoc ACK FIN.");
            }

            long elapsed = System.currentTimeMillis() - startTime;
            double seconds = elapsed / 1000.0;
            double mbps = seconds > 0
                    ? (fileData.length * 8.0 / 1_000_000.0) / seconds : 0;

            System.out.println("[SUCCESS] Receiver da nhan file va xac minh SHA-256.");
            System.out.println("Thoi gian: " + elapsed + " ms");
            System.out.printf("Toc do: %.2f Mbps%n", mbps);
        }
    }

    private static byte[] createMetadataPacket(
            String fileName, long fileSize) throws IOException {

        byte[] nameBytes = fileName.getBytes(StandardCharsets.UTF_8);

        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(buffer)) {
            out.writeInt(nameBytes.length);
            out.write(nameBytes);
            out.writeLong(fileSize);
        }

        return createPacket(0, Protocol.TYPE_DATA, buffer.toByteArray());
    }

    private static byte[] createPacket(
            int seq, byte type, byte[] payload) throws IOException {

        byte[] header = Protocol.makeHeader(seq, type, payload.length);

        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        buffer.write(header);
        buffer.write(payload);

        return buffer.toByteArray();
    }

    private static void sendPacket(
            DatagramSocket socket, byte[] data,
            InetAddress address, int port) throws IOException {

        DatagramPacket packet = new DatagramPacket(
                data, data.length, address, port);
        socket.send(packet);
    }

    private static int readAckSequence(
            DatagramPacket packet) throws IOException {

        if (!Protocol.hasValidMagic(packet.getData())
                || packet.getLength() < Protocol.headerSize()) {
            throw new IOException("Goi ACK khong hop le.");
        }

        ByteBuffer buffer = ByteBuffer.wrap(
                packet.getData(),
                packet.getOffset(),
                packet.getLength());

        buffer.position(AppConfig.MAGIC_SIZE);
        int seq = buffer.getInt();
        byte type = buffer.get();

        if (type != Protocol.TYPE_ACK) {
            throw new IOException("Nhan duoc goi khong phai ACK.");
        }

        return seq;
    }
}
