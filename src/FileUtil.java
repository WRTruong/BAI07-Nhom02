import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

// Kiem tra tep va ten tep dung chung cho ca TCP va UDP.
final class FileUtil {

    private FileUtil() {
    }

    static void validateFile(Path file) throws IOException {
        if (!Files.exists(file)) {
            throw new IOException("Khong tim thay tep: " + file);
        }
        if (!Files.isRegularFile(file)) {
            throw new IOException("Khong phai tep thuong: " + file);
        }
    }

    static boolean isSafeFileName(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return false;
        }
        if (fileName.equals(".") || fileName.equals("..")) {
            return false;
        }
        if (fileName.indexOf('/') >= 0 || fileName.indexOf('\\') >= 0) {
            return false;
        }
        if (fileName.indexOf('\n') >= 0 || fileName.indexOf('\r') >= 0) {
            return false;
        }
        return fileName.indexOf('\0') < 0;
    }
}
