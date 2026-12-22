import java.io.IOException;
import java.net.DatagramSocket;
import java.nio.file.Path;
import java.nio.file.Paths;

// THANH VIEN 3: cai dat UDP sliding window Go-Back-N (yeu cau nang cao).
public class UdpGoBackNSender {

    public static void run(String[] args) throws IOException {
        String host = Main.getStringArg(args, "--host", "127.0.0.1");
        int port = Main.getIntArg(args, "--port", AppConfig.UDP_PORT);
        Path file = Paths.get(Main.getStringArg(args, "--file", "testdata/test50mb.bin"));

        System.out.println("[UDP GBN Sender] Gui tep " + file + " toi " + host + ":" + port);
        System.out.println("[UDP GBN Sender] Cua so truot: " + AppConfig.WINDOW_SIZE);
        System.out.println("[UDP GBN Sender] TODO: cai dat cua so truot Go-Back-N.");

        try (DatagramSocket socket = new DatagramSocket()) {
            // TODO: doc file thanh danh sach chunk
            // TODO: gui toi da WINDOW_SIZE goi chua ACK
            // TODO: khi timeout, gui lai tu goi bi mat
            // TODO: tang so thu tu va cap nhat cua so khi nhan ACK
            System.out.println("[UDP GBN Sender] Khung socket san sang.");
        }
    }
}
