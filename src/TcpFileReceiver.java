import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.Locale;

// THANH VIEN 1: nhan tep qua TCP va kiem tra checksum SHA-256.
public class TcpFileReceiver {

    private static final int READ_TIMEOUT_MS = 300_000;

    public static void run(String[] args) throws IOException {
        int port = Main.getIntArg(args, "--port", AppConfig.TCP_PORT);
        String outDirArg = Main.getStringArg(args, "--out", "received");
        Path outDir = Paths.get(outDirArg);
        Files.createDirectories(outDir);

        System.out.println("[TCP Receiver] Lang nghe cong " + port);
        System.out.println("[TCP Receiver] Thu muc nhan: " + outDir.toAbsolutePath());

        try (ServerSocket serverSocket = new ServerSocket()) {
            serverSocket.setReuseAddress(true);
            serverSocket.bind(new InetSocketAddress(port));
            System.out.println("[TCP Receiver] San sang. Cho client ket noi...");

            while (true) {
                try (Socket socket = serverSocket.accept()) {
                    handleClient(socket, outDir);
                } catch (IOException e) {
                    System.out.println("[TCP Receiver] Loi ket noi: " + e.getMessage());
                }
            }
        }
    }

    private static void handleClient(Socket socket, Path outDir) throws IOException {
        socket.setSoTimeout(READ_TIMEOUT_MS);
        long startNs = System.nanoTime();

        try (DataInputStream in = new DataInputStream(
                new BufferedInputStream(socket.getInputStream()));
             DataOutputStream out = new DataOutputStream(
                     new BufferedOutputStream(socket.getOutputStream()))) {

            System.out.println("[TCP Receiver] Ket noi tu " + socket.getRemoteSocketAddress());

            byte[] magic = new byte[AppConfig.MAGIC_SIZE];
            in.readFully(magic);
            if (!Protocol.hasValidMagic(magic)) {
                sendStatus(out, "FAIL invalid magic");
                System.out.println("[TCP Receiver] Tu choi: magic khong hop le.");
                return;
            }

            String fileName = StreamUtil.readLineUtf8(in, 4096);
            if (!isSafeFileName(fileName)) {
                sendStatus(out, "FAIL invalid file name");
                System.out.println("[TCP Receiver] Tu choi: ten tep khong hop le.");
                return;
            }

            long size = in.readLong();
            if (size < 0) {
                sendStatus(out, "FAIL invalid size");
                System.out.println("[TCP Receiver] Tu choi: kich thuoc khong hop le.");
                return;
            }

            System.out.println("[TCP Receiver] Bat dau nhan " + fileName
                    + " (" + size + " byte)");

            Path temp = Files.createTempFile(outDir, "tcp-", ".part");
            boolean moved = false;
            try {
                try (OutputStream fileOut = new BufferedOutputStream(Files.newOutputStream(temp))) {
                    byte[] buffer = new byte[AppConfig.CHUNK_SIZE];
                    long remaining = size;
                    long received = 0;
                    int lastPercent = -1;

                    while (remaining > 0) {
                        int toRead = (int) Math.min(buffer.length, remaining);
                        int n = in.read(buffer, 0, toRead);
                        if (n == -1) {
                            throw new EOFException("Ket thuc som, con thieu "
                                    + remaining + " byte.");
                        }
                        fileOut.write(buffer, 0, n);
                        remaining -= n;
                        received += n;

                        int percent = size == 0 ? 100 : (int) (received * 100 / size);
                        if (percent >= lastPercent + 10 || percent == 100) {
                            System.out.printf(Locale.ROOT,
                                    "[TCP Receiver] Tien do: %d%%%n", percent);
                            lastPercent = percent;
                        }
                    }
                }

                byte[] expected = new byte[32];
                in.readFully(expected);

                byte[] actual = ChecksumUtil.sha256(temp);
                String actualHex = ChecksumUtil.toHex(actual);
                if (!MessageDigest.isEqual(expected, actual)) {
                    sendStatus(out, "FAIL checksum mismatch");
                    System.out.println("[TCP Receiver] Checksum KHONG khop.");
                    System.out.println("[TCP Receiver] Gui : " + ChecksumUtil.toHex(expected));
                    System.out.println("[TCP Receiver] Nhan: " + actualHex);
                    return;
                }

                Path target = outDir.resolve(fileName);
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
                moved = true;

                long elapsedNs = System.nanoTime() - startNs;
                double elapsedMs = elapsedNs / 1_000_000.0;
                double elapsedSec = Math.max(elapsedNs / 1_000_000_000.0, 1e-9);
                double mbPerSec = (size / 1048576.0) / elapsedSec;
                double mbps = (size * 8.0 / 1_000_000.0) / elapsedSec;

                sendStatus(out, "OK");
                System.out.printf(Locale.ROOT,
                        "[TCP Receiver] Da nhan %s: %d byte trong %.1f ms | %.2f MB/s | %.2f Mbps%n",
                        fileName, size, elapsedMs, mbPerSec, mbps);
                System.out.println("[TCP Receiver] SHA-256: " + actualHex + " (khop)");
                System.out.println("[TCP Receiver] Da luu: " + target.toAbsolutePath());
            } catch (IOException e) {
                try {
                    sendStatus(out, "FAIL " + e.getMessage());
                } catch (IOException ignored) {
                }
                throw e;
            } finally {
                if (!moved) {
                    Files.deleteIfExists(temp);
                }
            }
        }
    }

    private static void sendStatus(DataOutputStream out, String status) throws IOException {
        StreamUtil.writeLineUtf8(out, status);
    }

    private static boolean isSafeFileName(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return false;
        }
        if (fileName.equals(".") || fileName.equals("..")) {
            return false;
        }
        if (fileName.indexOf('/') >= 0 || fileName.indexOf('\\') >= 0) {
            return false;
        }
        return fileName.indexOf('\0') < 0;
    }
}
