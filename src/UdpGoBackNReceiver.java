import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

public class UdpGoBackNReceiver {

    public static void run(String[] args) throws IOException {
        int port = Main.getIntArg(args, "--port", AppConfig.UDP_PORT);
        Path outDir = Paths.get(
                Main.getStringArg(args, "--out", "received"));

        Files.createDirectories(outDir);

        System.out.println("[UDP GBN Receiver] Lang nghe cong " + port);
        System.out.println("[UDP GBN Receiver] Cua so: "
                + AppConfig.WINDOW_SIZE);

        try (DatagramSocket socket = new DatagramSocket(port)) {

            int expectedSeq = 0;
            long expectedFileSize = -1;
            long receivedBytes = 0;

            Path tempFile = null;
            Path finalFile = null;
            java.io.OutputStream fileOut = null;
            MessageDigest digest = createDigest();

            boolean completed = false;
            int completedFinSeq = -1;

            byte[] receiveBuffer = new byte[65507];

            while (true) {
                DatagramPacket packet = new DatagramPacket(
                        receiveBuffer, receiveBuffer.length);

                socket.receive(packet);

                if (!Protocol.hasValidMagic(packet.getData())
                        || packet.getLength() < Protocol.headerSize()) {
                    System.out.println("[DROP] Goi tin khong hop le.");
                    continue;
                }

                ByteBuffer header = ByteBuffer.wrap(
                        packet.getData(),
                        packet.getOffset(),
                        packet.getLength());

                header.position(AppConfig.MAGIC_SIZE);

                int seq = header.getInt();
                byte type = header.get();
                int payloadLength = header.getInt();

                if (payloadLength < 0
                        || payloadLength != packet.getLength()
                        - Protocol.headerSize()) {
                    System.out.println("[DROP] Sai do dai payload.");
                    continue;
                }

                int payloadOffset = packet.getOffset()
                        + Protocol.headerSize();

                byte[] payload = Arrays.copyOfRange(
                        packet.getData(),
                        payloadOffset,
                        payloadOffset + payloadLength);

                // Neu FIN da hoan tat, van tra loi FIN gui lai
                // trong khoang linger de tranh mat ACK FIN.
                if (completed) {
                    if (type == Protocol.TYPE_FIN && seq == completedFinSeq) {
                        sendAck(socket, packet, seq, (byte) 1);
                    }
                    continue;
                }

                if (type == Protocol.TYPE_DATA) {

                    if (seq == expectedSeq) {

                        if (seq == 0) {
                            // DATA seq 0 chua metadata.
                            Metadata metadata = parseMetadata(payload);

                            String safeName = Paths.get(metadata.fileName)
                                    .getFileName().toString();

                            if (safeName.isBlank()
                                    || !safeName.equals(metadata.fileName)) {
                                throw new IOException("Ten file khong hop le.");
                            }

                            expectedFileSize = metadata.fileSize;

                            if (expectedFileSize < 0) {
                                throw new IOException("Kich thuoc file khong hop le.");
                            }

                            finalFile = outDir.resolve(safeName);
                            tempFile = outDir.resolve(safeName + ".part");

                            fileOut = Files.newOutputStream(tempFile);

                            System.out.println("[INFO] Ten file: " + safeName);
                            System.out.println("[INFO] Kich thuoc: "
                                    + expectedFileSize + " bytes");

                        } else {
                            // DATA tu seq 1 tro di chua noi dung file.
                            if (fileOut == null) {
                                throw new IOException(
                                        "Chua nhan duoc metadata cua file.");
                            }

                            if (receivedBytes + payload.length
                                    > expectedFileSize) {
                                throw new IOException(
                                        "Du lieu nhan vuot qua kich thuoc file.");
                            }

                            fileOut.write(payload);
                            digest.update(payload);
                            receivedBytes += payload.length;
                        }

                        expectedSeq++;

                        System.out.println("[RECEIVE] seq=" + seq
                                + " | bytes=" + payload.length);

                    } else if (seq < expectedSeq) {
                        // Goi trung: khong ghi lai, chi gui lai ACK.
                        System.out.println("[DUPLICATE] seq=" + seq);

                    } else {
                        // Goi den sai thu tu: bo qua.
                        System.out.println("[OUT OF ORDER] seq=" + seq
                                + ", expected=" + expectedSeq);
                    }

                    // ACK goi dung cuoi cung da nhan lien tuc.
                    sendAck(socket, packet, expectedSeq - 1, (byte) 0);

                } else if (type == Protocol.TYPE_FIN) {

                    if (seq != expectedSeq) {
                        // FIN den khi van con thieu DATA.
                        sendAck(socket, packet, expectedSeq - 1, (byte) 0);
                        continue;
                    }

                    boolean valid = payload.length == 32
                            && receivedBytes == expectedFileSize
                            && Arrays.equals(payload, digest.digest());

                    if (fileOut != null) {
                        fileOut.close();
                        fileOut = null;
                    }

                    if (valid) {
                        Files.move(tempFile, finalFile,
                                StandardCopyOption.REPLACE_EXISTING);

                        System.out.println("[SUCCESS] Da nhan file: "
                                + finalFile);
                        System.out.println("[SUCCESS] SHA-256 hop le.");

                        completed = true;
                        completedFinSeq = seq;

                        // ACK FIN co payload 1 byte = 1 (thanh cong).
                        sendAck(socket, packet, seq, (byte) 1);

                        // Cho ACK FIN bi gui lai neu ACK dau tien bi mat.
                        socket.setSoTimeout(AppConfig.TIMEOUT_MS * 2);

                        long lingerEnd = System.currentTimeMillis()
                                + AppConfig.TIMEOUT_MS * 2L;

                        while (System.currentTimeMillis() < lingerEnd) {
                            try {
                                DatagramPacket duplicateFin =
                                        new DatagramPacket(
                                                receiveBuffer,
                                                receiveBuffer.length);

                                socket.receive(duplicateFin);

                                if (Protocol.hasValidMagic(
                                        duplicateFin.getData())
                                        && duplicateFin.getLength()
                                        >= Protocol.headerSize()) {

                                    ByteBuffer b = ByteBuffer.wrap(
                                            duplicateFin.getData(),
                                            duplicateFin.getOffset(),
                                            duplicateFin.getLength());

                                    b.position(AppConfig.MAGIC_SIZE);
                                    int duplicateSeq = b.getInt();
                                    byte duplicateType = b.get();

                                    if (duplicateType == Protocol.TYPE_FIN
                                            && duplicateSeq == completedFinSeq) {
                                        sendAck(socket, duplicateFin,
                                                completedFinSeq, (byte) 1);
                                    }
                                }

                            } catch (SocketTimeoutException e) {
                                break;
                            }
                        }

                        break;

                    } else {
                        System.out.println("[ERROR] File khong hop le: "
                                + "sai kich thuoc hoac SHA-256.");

                        sendAck(socket, packet, seq, (byte) 0);

                        if (tempFile != null) {
                            Files.deleteIfExists(tempFile);
                        }

                        break;
                    }

                } else {
                    System.out.println("[DROP] Loai goi khong ho tro: "
                            + type);
                }
            }

            if (fileOut != null) {
                fileOut.close();
            }

            if (!completed && tempFile != null) {
                Files.deleteIfExists(tempFile);
            }
        }
    }

    private static Metadata parseMetadata(byte[] payload)
            throws IOException {

        try (DataInputStream in = new DataInputStream(
                new ByteArrayInputStream(payload))) {

            int nameLength = in.readInt();

            if (nameLength <= 0 || nameLength > 1024
                    || nameLength > in.available() - 8) {
                throw new IOException("Metadata khong hop le.");
            }

            byte[] nameBytes = new byte[nameLength];
            in.readFully(nameBytes);

            long fileSize = in.readLong();

            if (in.available() != 0) {
                throw new IOException("Metadata co du lieu thua.");
            }

            String fileName = new String(
                    nameBytes, StandardCharsets.UTF_8);

            return new Metadata(fileName, fileSize);
        }
    }

    private static MessageDigest createDigest() {
        try {
            return MessageDigest.getInstance(
                    AppConfig.CHECKSUM_ALGORITHM);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(
                    "Khong ho tro SHA-256.", e);
        }
    }

    private static void sendAck(
            DatagramSocket socket,
            DatagramPacket receivedPacket,
            int ackSeq,
            byte status) throws IOException {

        byte[] payload;

        // ACK DATA khong co payload.
        // ACK FIN co 1 byte status: 1 = thanh cong, 0 = that bai.
        if (receivedPacket.getData()[
                receivedPacket.getOffset() + 8] == Protocol.TYPE_FIN) {
            payload = new byte[]{status};
        } else {
            payload = new byte[0];
        }

        byte[] header = Protocol.makeHeader(
                ackSeq, Protocol.TYPE_ACK, payload.length);

        ByteBuffer buffer = ByteBuffer.allocate(
                header.length + payload.length);

        buffer.put(header);
        buffer.put(payload);

        DatagramPacket ack = new DatagramPacket(
                buffer.array(),
                buffer.array().length,
                receivedPacket.getAddress(),
                receivedPacket.getPort());

        socket.send(ack);
        System.out.println("[ACK] " + ackSeq);
    }

    private static class Metadata {
        String fileName;
        long fileSize;

        Metadata(String fileName, long fileSize) {
            this.fileName = fileName;
            this.fileSize = fileSize;
        }
    }
}
