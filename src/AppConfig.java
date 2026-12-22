// Cau hinh rieng cua nhom 02 cho BAI07-BT03.
// Moi thanh vien dung cac hang so nay, khong hard-code gia tri khac.
public final class AppConfig {

    public static final String GROUP_CODE = "02";
    public static final String MAGIC = "G021";          // "G" + ma nhom 2 chu so + phien ban
    public static final int MAGIC_SIZE = 4;

    public static final int TCP_PORT = 6000 + 10 * 2;  // 6020
    public static final int UDP_PORT = TCP_PORT + 1;    // 6021

    public static final double LOSS_RATE = 0.15;        // 15% = 5% * ((2 mod 3) + 1)

    public static final int CHUNK_SIZE = 8192;          // kich thuoc mot goi du lieu (byte)
    public static final int WINDOW_SIZE = 8;            // kich thuoc cua so truot Go-Back-N
    public static final int TIMEOUT_MS = 500;           // timeout cho ACK (ms)
    public static final int MAX_RETRIES = 10;           // so lan gui lai toi da

    public static final String CHECKSUM_ALGORITHM = "SHA-256";

    private AppConfig() {
    }
}
