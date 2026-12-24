import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;

// Cac thao tac dung chung cho UDP stop-and-wait va Go-Back-N.
final class UdpTransfer {

    private UdpTransfer() {
    }

    static void send(DatagramSocket socket, UdpPacket packet, InetSocketAddress target)
            throws IOException {
        socket.send(packet.toDatagram(target));
    }

    // Gui mot goi va cho ACK co dung so thu tu. Timeout thi gui lai toi da MAX_RETRIES lan.
    static UdpPacket sendAndWaitAck(DatagramSocket socket, InetSocketAddress target,
            UdpPacket packet, int expectedAckSeq, int timeoutMs, long[] retransmissions)
            throws IOException {
        byte[] bytes = packet.toBytes();
        byte[] ackBuffer = new byte[Protocol.headerSize() + 4096];
        DatagramPacket ackDatagram = new DatagramPacket(ackBuffer, ackBuffer.length);
        long timeoutNs = Math.max(1, timeoutMs) * 1_000_000L;

        for (int attempt = 0; attempt <= AppConfig.MAX_RETRIES; attempt++) {
            if (attempt > 0) {
                retransmissions[0]++;
            }
            socket.send(new DatagramPacket(bytes, bytes.length, target));
            long deadline = System.nanoTime() + timeoutNs;

            while (true) {
                long remainingNs = deadline - System.nanoTime();
                if (remainingNs <= 0) {
                    break;
                }
                socket.setSoTimeout((int) Math.max(1L, remainingNs / 1_000_000L));
                try {
                    ackDatagram.setLength(ackBuffer.length);
                    socket.receive(ackDatagram);
                } catch (SocketTimeoutException e) {
                    break;
                }
                UdpPacket ack = UdpPacket.parse(ackDatagram.getData(),
                        ackDatagram.getOffset(), ackDatagram.getLength());
                if (ack != null && ack.type == Protocol.TYPE_ACK && ack.seq == expectedAckSeq) {
                    return ack;
                }
                // ACK cu/khong hop le: bo qua va tiep tuc cho den het timeout.
            }
        }
        throw new IOException("Khong nhan duoc ACK seq=" + expectedAckSeq + " sau "
                + (AppConfig.MAX_RETRIES + 1) + " lan gui");
    }

    static void sendMetaAndWaitAck(DatagramSocket socket, InetSocketAddress target,
            String fileName, long fileSize, byte[] checksum, int timeoutMs,
            long[] retransmissions) throws IOException {
        UdpPacket meta = new UdpPacket(Protocol.META_SEQ, Protocol.TYPE_META,
                Protocol.encodeMeta(fileName, fileSize, checksum));
        sendAndWaitAck(socket, target, meta, Protocol.META_SEQ, timeoutMs, retransmissions);
    }

    static Protocol.FinalStatus sendFinAndWaitAck(DatagramSocket socket, InetSocketAddress target,
            int finSeq, int timeoutMs, long[] retransmissions) throws IOException {
        UdpPacket fin = new UdpPacket(finSeq, Protocol.TYPE_FIN, new byte[0]);
        UdpPacket ack = sendAndWaitAck(socket, target, fin, finSeq, timeoutMs, retransmissions);
        Protocol.FinalStatus status = Protocol.decodeFinalStatus(ack.payload);
        if (status == null) {
            throw new IOException("ACK cua FIN khong co trang thai hop le");
        }
        return status;
    }
}
