import java.net.DatagramPacket;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

// Goi UDP cua nhom 02: magic + seq + type + length + payload.
final class UdpPacket {

    final int seq;
    final byte type;
    final byte[] payload;

    UdpPacket(int seq, byte type, byte[] payload) {
        this.seq = seq;
        this.type = type;
        this.payload = payload == null ? new byte[0] : payload;
    }

    byte[] toBytes() {
        ByteBuffer bb = ByteBuffer.allocate(Protocol.headerSize() + payload.length);
        bb.put(AppConfig.MAGIC.getBytes(StandardCharsets.US_ASCII));
        bb.putInt(seq);
        bb.put(type);
        bb.putInt(payload.length);
        bb.put(payload);
        return bb.array();
    }

    DatagramPacket toDatagram(InetSocketAddress target) {
        byte[] data = toBytes();
        return new DatagramPacket(data, data.length, target);
    }

    static UdpPacket parse(byte[] data, int offset, int length) {
        int headerSize = Protocol.headerSize();
        if (data == null || offset < 0 || length < headerSize || offset + length > data.length) {
            return null;
        }
        for (int i = 0; i < AppConfig.MAGIC_SIZE; i++) {
            if (data[offset + i] != (byte) AppConfig.MAGIC.charAt(i)) {
                return null;
            }
        }
        ByteBuffer bb = ByteBuffer.wrap(data, offset, length);
        bb.position(offset + AppConfig.MAGIC_SIZE);
        int seq = bb.getInt();
        byte type = bb.get();
        int payloadLength = bb.getInt();
        if (payloadLength < 0 || payloadLength != length - headerSize) {
            return null;
        }
        byte[] payload = new byte[payloadLength];
        bb.get(payload);
        return new UdpPacket(seq, type, payload);
    }
}
