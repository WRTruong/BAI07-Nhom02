import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

// THANH VIEN 2: cai dat UDP stop-and-wait.
// Co che: gui 1 goi, cho ACK, timeout thi gui lai.
public class UdpStopAndWaitSender {

    public static void run(String[] args) throws IOException {
        String host = Main.getStringArg(args, "--host", "127.0.0.1");
        int port = Main.getIntArg(args, "--port", AppConfig.UDP_PORT);
        Path file = Paths.get(Main.getStringArg(args, "--file", "testdata/test50mb.bin"));

        if (!Files.exists(file)) {
            System.out.println("Khong tim thay tep: " + file);
            return;
        }

        InetAddress addr = InetAddress.getByName(host);
        System.out.println("[UDP SW Sender] Gui tep " + file + " toi " + host + ":" + port);
        System.out.println("[UDP SW Sender] TODO: chia tep thanh goi, gui tung goi va cho ACK.");

        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setSoTimeout(AppConfig.TIMEOUT_MS);
            // TODO: doc file theo chunk, dong goi voi Protocol.makeHeader(seq, TYPE_DATA, length)
            // TODO: gui goi, cho ACK, gui lai neu timeout
            // TODO: gui goi TYPE_FIN khi het du lieu
            System.out.println("[UDP SW Sender] Khung socket san sang.");
        }
    }
}
