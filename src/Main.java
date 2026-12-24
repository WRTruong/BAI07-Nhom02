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
            System.exit(1);
        }

        try {
            switch (mode) {
                case "tcp-receiver" -> TcpFileReceiver.run(args);
                case "tcp-sender" -> TcpFileSender.run(args);
                case "udp-sw-receiver" -> UdpStopAndWaitReceiver.run(args);
                case "udp-sw-sender" -> UdpStopAndWaitSender.run(args);
                case "udp-gbn-receiver" -> UdpGoBackNReceiver.run(args);
                case "udp-gbn-sender" -> UdpGoBackNSender.run(args);
                default -> {
                    System.out.println("Mode khong hop le: " + mode);
                    System.exit(1);
                }
            }
        } catch (Exception e) {
            System.out.println("Loi: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        }
    }

    static boolean hasFlag(String[] args, String key) {
        return contains(args, key);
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

    static double getDoubleArg(String[] args, String key, double defaultValue) {
        String v = getArg(args, key);
        return v == null ? defaultValue : Double.parseDouble(v);
    }

    private static void printHelp() {
        System.out.println("BAI07-BT03 - Truyen tep TCP so voi UDP tin cay (Nhom "
                + AppConfig.GROUP_CODE + ")");
        System.out.println("Magic: " + AppConfig.MAGIC + " | TCP: " + AppConfig.TCP_PORT
                + " | UDP: " + AppConfig.UDP_PORT + " | Loss: " + (int) (AppConfig.LOSS_RATE * 100) + "%");
        System.out.println();
        System.out.println("Cach dung:");
        System.out.println("  java Main --mode tcp-receiver --port 6020 --out received");
        System.out.println("  java Main --mode tcp-sender --host localhost --port 6020 --file testdata/test50mb.bin --loss 0 --csv docs/measurements.csv");
        System.out.println("  java Main --mode udp-sw-receiver --port 6021 --out received --simulate-loss 0");
        System.out.println("  java Main --mode udp-sw-sender --host localhost --port 6021 --file testdata/test50mb.bin --loss 0 --csv docs/measurements.csv");
        System.out.println("  java Main --mode udp-gbn-receiver --port 6021 --out received --simulate-loss 0");
        System.out.println("  java Main --mode udp-gbn-sender --host localhost --port 6021 --file testdata/test50mb.bin --window 8 --loss 0 --csv docs/measurements.csv");
        System.out.println();
        System.out.println("Tuy chon chung: --host <ten mien/IP> (nen dung ten mien trong VPN/hosts), --loss <0|15> la nhan ti le mat goi,");
        System.out.println("  --csv <file> de ghi so lieu, --timeout <ms> de doi ACK (mac dinh " + AppConfig.TIMEOUT_MS + " ms),");
        System.out.println("  --once (receiver chi nhan mot lan truyen roi thoat, dung khi do tu dong).");
        System.out.println("Tuy chon UDP receiver: --simulate-loss <0..99> bat cong tac gia lap mat goi.");
        System.out.println("Tuy chon Go-Back-N: --window <so goi> (mac dinh " + AppConfig.WINDOW_SIZE + ").");
    }
}
