import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

// Mo ta dinh dang goi tin chung cho BAI07-BT03.
//
// Moi goi tin bat dau bang 4 byte dinh danh: "G021".
// Phan sau phu thuoc vao che do TCP hoac UDP.
//
// TCP (stream):
//   0. Client gui magic "G021" (4 byte)
//   1. Client gui ten tep (UTF-8) + '\n'
//   2. Client gui kich thuoc tep (long, 8 byte)
//   3. Client gui noi dung tep theo CHUNK_SIZE
//   4. Client gui checksum SHA-256 (32 byte)
//   5. Server tra ve "OK\n" hoac "FAIL <ly do>\n"
//
// UDP (datagram), moi goi (byte order: big-endian):
//   - 4 byte magic "G021"
//   - 4 byte so thu tu goi (int)
//   - 1 byte loai goi: 0 = DATA, 1 = ACK, 2 = FIN, 3 = META
//   - 4 byte do dai du lieu (int)
//   - N byte du lieu
//
// Cac loai goi UDP:
//   META (seq = -1): thong tin tep: nameLen (4) + ten (UTF-8) + size (8) + SHA-256 (32)
//   DATA (seq = 0..N-1): mot phan noi dung tep
//   ACK  (seq = -1): xac nhan META; seq = 0..N-1: xac nhan DATA; seq = N: xac nhan FIN
//   FIN  (seq = N): ket thuc du lieu; ACK cua FIN co payload trang thai (OK/FAIL + thong ke)
public final class Protocol {

    public static final byte TYPE_DATA = 0;
    public static final byte TYPE_ACK = 1;
    public static final byte TYPE_FIN = 2;
    public static final byte TYPE_META = 3;

    public static final int META_SEQ = -1;
    public static final int SHA256_SIZE = 32;

    public static final byte STATUS_OK = 0;
    public static final byte STATUS_FAIL = 1;

    private Protocol() {
    }

    public static boolean hasValidMagic(byte[] data) {
        if (data == null || data.length < AppConfig.MAGIC_SIZE) {
            return false;
        }
        String magic = new String(data, 0, AppConfig.MAGIC_SIZE, StandardCharsets.US_ASCII);
        return AppConfig.MAGIC.equals(magic);
    }

    public static byte[] makeHeader(int seq, byte type, int length) {
        ByteBuffer bb = ByteBuffer.allocate(AppConfig.MAGIC_SIZE + 4 + 1 + 4);
        bb.put(AppConfig.MAGIC.getBytes(StandardCharsets.US_ASCII));
        bb.putInt(seq);
        bb.put(type);
        bb.putInt(length);
        return bb.array();
    }

    public static int headerSize() {
        return AppConfig.MAGIC_SIZE + 4 + 1 + 4;
    }

    public static byte[] encodeMeta(String fileName, long fileSize, byte[] sha256) {
        if (fileName == null || sha256 == null || sha256.length != SHA256_SIZE) {
            throw new IllegalArgumentException("Metadata tep khong hop le");
        }
        byte[] nameBytes = fileName.getBytes(StandardCharsets.UTF_8);
        ByteBuffer bb = ByteBuffer.allocate(4 + nameBytes.length + 8 + SHA256_SIZE);
        bb.putInt(nameBytes.length);
        bb.put(nameBytes);
        bb.putLong(fileSize);
        bb.put(sha256);
        return bb.array();
    }

    public static FileMeta decodeMeta(byte[] payload) throws IOException {
        if (payload == null || payload.length < 4 + 8 + SHA256_SIZE) {
            throw new IOException("Metadata tep qua ngan");
        }
        ByteBuffer bb = ByteBuffer.wrap(payload);
        int nameLen = bb.getInt();
        if (nameLen <= 0 || nameLen > 4096 || 4 + nameLen + 8 + SHA256_SIZE != payload.length) {
            throw new IOException("Metadata tep sai dinh dang");
        }
        byte[] nameBytes = new byte[nameLen];
        bb.get(nameBytes);
        String fileName = new String(nameBytes, StandardCharsets.UTF_8);
        long fileSize = bb.getLong();
        byte[] sha256 = new byte[SHA256_SIZE];
        bb.get(sha256);
        if (fileName.isBlank() || fileSize < 0) {
            throw new IOException("Metadata tep khong hop le");
        }
        return new FileMeta(fileName, fileSize, sha256);
    }

    // Payload ACK cho FIN: status (1) + dropped (8) + offered (8) + msgLen (4) + msg (UTF-8)
    public static byte[] encodeFinalStatus(boolean ok, long dropped, long offered, String message) {
        byte[] msg = (message == null ? "" : message).getBytes(StandardCharsets.UTF_8);
        ByteBuffer bb = ByteBuffer.allocate(1 + 8 + 8 + 4 + msg.length);
        bb.put(ok ? STATUS_OK : STATUS_FAIL);
        bb.putLong(dropped);
        bb.putLong(offered);
        bb.putInt(msg.length);
        bb.put(msg);
        return bb.array();
    }

    public static FinalStatus decodeFinalStatus(byte[] payload) {
        if (payload == null || payload.length < 1 + 8 + 8 + 4) {
            return null;
        }
        ByteBuffer bb = ByteBuffer.wrap(payload);
        byte status = bb.get();
        long dropped = bb.getLong();
        long offered = bb.getLong();
        int msgLen = bb.getInt();
        if (msgLen < 0 || msgLen != bb.remaining()) {
            return null;
        }
        byte[] msg = new byte[msgLen];
        bb.get(msg);
        return new FinalStatus(status == STATUS_OK, dropped, offered,
                new String(msg, StandardCharsets.UTF_8));
    }

    public record FileMeta(String fileName, long fileSize, byte[] sha256) {
    }

    public record FinalStatus(boolean ok, long dropped, long offered, String message) {
        public double actualLossPercent() {
            return offered <= 0 ? 0.0 : 100.0 * dropped / offered;
        }
    }
}
