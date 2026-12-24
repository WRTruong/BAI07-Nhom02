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
// UDP (datagram), moi goi (dung chung cho stop-and-wait va Go-Back-N):
//   - 4 byte magic "G021"
//   - 4 byte so thu tu goi (int)
//   - 1 byte loai goi: 0 = DATA, 1 = ACK, 2 = FIN
//   - 4 byte do dai du lieu (int)
//   - N byte du lieu
//
// Quy uoc noi dung (payload) cho UDP:
//   - DATA seq 0        : metadata "<ten tep>\n<kich thuoc byte>" (UTF-8)
//   - DATA seq 1..N     : du lieu tep, moi goi toi da CHUNK_SIZE byte
//   - FIN seq N+1       : payload 32 byte = SHA-256 cua ca tep
//   - ACK seq k         : xac nhan goi seq k, payload rong (13 byte)
public final class Protocol {

    public static final byte TYPE_DATA = 0;
    public static final byte TYPE_ACK = 1;
    public static final byte TYPE_FIN = 2;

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

    public static byte[] makePacket(int seq, byte type, byte[] data, int offset, int length) {
        byte[] header = makeHeader(seq, type, length);
        byte[] packet = new byte[header.length + length];
        System.arraycopy(header, 0, packet, 0, header.length);
        if (length > 0) {
            System.arraycopy(data, offset, packet, header.length, length);
        }
        return packet;
    }
}
