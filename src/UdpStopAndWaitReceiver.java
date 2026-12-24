import java.io.IOException;

// Nhom 02 - cai dat nhan UDP stop-and-wait va loai goi trung.
public class UdpStopAndWaitReceiver {

    public static void run(String[] args) throws IOException {
        UdpReceiverCore.run(args, false);
    }
}
