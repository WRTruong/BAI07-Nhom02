import java.io.*;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

// THANH VIEN 1: cai dat gui tep qua TCP.
// TODO: gui ten tep, kich thuoc, noi dung, checksum SHA-256.
public class TcpFileSender {

    public static void run(String[] args) throws IOException {
        String host = Main.getStringArg(args, "--host", "127.0.0.1");
        int port = Main.getIntArg(args, "--port", AppConfig.TCP_PORT);
        String fileArg = Main.getStringArg(args, "--file", "testdata/test50mb.bin");
        Path file = Paths.get(fileArg);

        if (!Files.exists(file)) {
            System.out.println("Khong tim thay tep: " + file);
            return;
        }

        System.out.println("[TCP Sender] Ket noi " + host + ":" + port);
        System.out.println("[TCP Sender] Tep: " + file + " (" + Files.size(file) + " byte)");
        System.out.println("[TCP Sender] TODO: gui ten, kich thuoc, noi dung va checksum.");

        // Khung ket noi san de thanh vien 1 hoan thien.
        try (Socket socket = new Socket(host, port);
             DataOutputStream out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
             DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream()))) {

            // TODO: out.writeUTF(file.getFileName().toString());
            // TODO: out.writeLong(Files.size(file));
            // TODO: doc file theo chunk va out.write(buffer, 0, n);
            // TODO: out.write(ChecksumUtil.sha256(file));
            // TODO: doc phan hoi "OK"/"FAIL" tu server.

            System.out.println("[TCP Sender] Khung ket noi san sang. Can hoan thien logic gui tep.");
        }
    }
}
