import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

// THANH VIEN 1: cai dat nhan tep qua TCP va kiem tra checksum.
public class TcpFileReceiver {

    public static void run(String[] args) throws IOException {
        int port = Main.getIntArg(args, "--port", AppConfig.TCP_PORT);
        String outDirArg = Main.getStringArg(args, "--out", "received");
        Path outDir = Paths.get(outDirArg);
        Files.createDirectories(outDir);

        System.out.println("[TCP Receiver] Lang nghe cong " + port);
        System.out.println("[TCP Receiver] Thu muc nhan: " + outDir.toAbsolutePath());
        System.out.println("[TCP Receiver] TODO: nhan ten, kich thuoc, noi dung, checksum va kiem tra.");

        try (ServerSocket serverSocket = new ServerSocket(port)) {
            System.out.println("[TCP Receiver] San sang. Cho client ket noi...");
            while (true) {
                try (Socket socket = serverSocket.accept();
                     DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
                     DataOutputStream out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()))) {

                    // TODO: String fileName = in.readUTF();
                    // TODO: long size = in.readLong();
                    // TODO: ghi file vao outDir theo chunk.
                    // TODO: doc 32 byte checksum va so sanh.
                    // TODO: out.writeUTF(ok ? "OK" : "FAIL");

                    System.out.println("[TCP Receiver] Da nhan mot ket noi tu " + socket.getRemoteSocketAddress());
                    System.out.println("[TCP Receiver] TODO: hoan thien logic nhan tep.");
                }
            }
        }
    }
}
