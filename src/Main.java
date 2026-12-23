// Diem vao chung cho ung dung BAI07-BT03.
//
// Vi du:
//   java Main --help
//   java Main --mode tcp-receiver --port 6020 --out received
//   java Main --mode tcp-sender --host 10.0.0.2 --port 6020 --file testdata/test50mb.bin
public class Main {

    public static void main(String[] args) {
        if (args.length == 0 || contains(args, "--help")) {
            printHelp();
            return;
        }

        String mode = getArg(args, "--mode");
        if (mode == null) {
            System.out.println("Thieu --mode. Dung --help de xem huong dan.");
            return;
        }

        try {
            switch (mode) {
                case "tcp-receiver" -> TcpFileReceiver.run(args);
                case "tcp-sender" -> TcpFileSender.run(args);
                case "udp-sw-receiver" -> UdpStopAndWaitReceiver.run(args);
                case "udp-sw-sender" -> UdpStopAndWaitSender.run(args);
                case "udp-gbn-receiver" -> UdpGoBackNReceiver.run(args);
                case "udp-gbn-sender" -> UdpGoBackNSender.run(args);
                default -> System.out.println("Mode khong hop le: " + mode);
            }
        } catch (Exception e) {
            System.out.println("Loi: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static boolean contains(String[] args, String key) {
        for (String a : args) {
            if (a.equals(key)) {
                return true;
            }
        }
        return false;
    }

    private static String getArg(String[] args, String key) {
        for (int i = 0; i < args.length - 1; i++) {
            if (args[i].equals(key)) {
                return args[i + 1];
            }
        }
        return null;
    }

    static int getIntArg(String[] args, String key, int defaultValue) {
        String v = getArg(args, key);
        return v == null ? defaultValue : Integer.parseInt(v);
    }

    static String getStringArg(String[] args, String key, String defaultValue) {
        String v = getArg(args, key);
        return v == null ? defaultValue : v;
    }

    private static void printHelp() {
        System.out.println("BAI07-BT03 - Truyen tep TCP so voi UDP tin cay (Nhom 02)");
        System.out.println("Magic: " + AppConfig.MAGIC + " | TCP: " + AppConfig.TCP_PORT
                + " | UDP: " + AppConfig.UDP_PORT + " | Loss: " + (int) (AppConfig.LOSS_RATE * 100) + "%");
        System.out.println();
        System.out.println("Cach dung:");
        System.out.println("  java Main --mode tcp-receiver --port 6020 --out received");
        System.out.println("  java Main --mode tcp-sender --host 127.0.0.1 --port 6020 --file testdata/test50mb.bin --loss 0 --csv docs/measurements.csv");
        System.out.println("  java Main --mode udp-sw-receiver --port 6021 --out received");
        System.out.println("  java Main --mode udp-sw-sender --host 127.0.0.1 --port 6021 --file testdata/test50mb.bin");
        System.out.println("  java Main --mode udp-gbn-receiver --port 6021 --out received");
        System.out.println("  java Main --mode udp-gbn-sender --host 127.0.0.1 --port 6021 --file testdata/test50mb.bin");
        System.out.println();
        System.out.println("Tuy chon TCP: --loss <0|15> de ghi nhan ti le mat goi, --csv <file> de ghi so lieu.");
    }
}
