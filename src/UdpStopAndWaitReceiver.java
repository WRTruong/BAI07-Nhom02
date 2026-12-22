import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

// THANH VIEN 2: cai dat nhan UDP stop-and-wait va loai goi trung.
public class UdpStopAndWaitReceiver {

    public static void run(String[] args) throws IOException {
        int port = Main.getIntArg(args, "--port", AppConfig.UDP_PORT);
        Path outDir = Paths.get(Main.getStringArg(args, "--out", "received"));
        Files.createDirectories(outDir);

        System.out.println("[UDP SW Receiver] Lang nghe cong " + port);
        System.out.println("[UDP SW Receiver] TODO: nhan goi, gui ACK, loai goi trung, ghi file.");

        try (DatagramSocket socket = new DatagramSocket(port)) {
            byte[] buffer = new byte[AppConfig.CHUNK_SIZE + Protocol.headerSize()];
            // TODO: vong lap nhan goi, kiem tra magic, so thu tu
            // TODO: ghi du lieu vao file, gui ACK
            // TODO: dung khi nhan TYPE_FIN
            System.out.println("[UDP SW Receiver] Khung socket san sang.");
        }
    }
}
