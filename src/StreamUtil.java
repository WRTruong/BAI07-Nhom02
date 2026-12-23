import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

// Doc/ghi dong UTF-8 cho giao thuc TCP (khong dung readLine/UTF-8 cua DataInputStream).
final class StreamUtil {

    private StreamUtil() {
    }

    static String readLineUtf8(DataInputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        while (true) {
            int b = in.read();
            if (b == -1) {
                if (buffer.size() == 0) {
                    return null;
                }
                break;
            }
            if (b == '\n') {
                break;
            }
            if (b == '\r') {
                continue;
            }
            if (buffer.size() >= maxBytes) {
                throw new IOException("Dong qua dai (> " + maxBytes + " byte)");
            }
            buffer.write(b);
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }

    static void writeLineUtf8(DataOutputStream out, String line) throws IOException {
        out.write(line.getBytes(StandardCharsets.UTF_8));
        out.writeByte('\n');
        out.flush();
    }
}
