import java.io.IOException;

// Nhom 02 - cai dat nhan UDP Go-Back-N va gui ACK.
public class UdpGoBackNReceiver {

    public static void run(String[] args) throws IOException {
        UdpReceiverCore.run(args, true);
    }
}
