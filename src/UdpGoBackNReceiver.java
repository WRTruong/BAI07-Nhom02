import java.io.IOException;
import java.net.DatagramSocket;
import java.nio.file.Path;
import java.nio.file.Paths;

// THANH VIEN 3: cai dat nhan UDP Go-Back-N va gui ACK.
public class UdpGoBackNReceiver {

    public static void run(String[] args) throws IOException {
        int port = Main.getIntArg(args, "--port", AppConfig.UDP_PORT);
        Path outDir = Paths.get(Main.getStringArg(args, "--out", "received"));

        System.out.println("[UDP GBN Receiver] Lang nghe cong " + port);
        System.out.println("[UDP GBN Receiver] TODO: nhan goi, gui ACK, ghi file theo thu tu.");

        try (DatagramSocket socket = new DatagramSocket(port)) {
            // TODO: nhan goi, kiem tra magic va so thu tu
            // TODO: gui ACK cho goi hop le
            // TODO: ghi du lieu theo thu tu, bo goi trung
            // TODO: dung khi nhan TYPE_FIN
            System.out.println("[UDP GBN Receiver] Khung socket san sang.");
        }
    }
}
