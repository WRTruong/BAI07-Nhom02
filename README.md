# BAI07 - BT03: Truyen tep TCP so voi UDP tin cay

Nhom 02. De bai: BT03.

## Thong tin nhom
- Ma nhom: 02
- Cong TCP: 6020
- Cong UDP: 6021
- Magic: G021
- Ti le mat goi gia lap: 15%
- Checksum: SHA-256
- Sliding window: Go-Back-N

## Yeu cau
- JDK 17 tro len.
- Maven 3.8+ hoac NetBeans 12+.
- Hai may o hai mang vat ly khac nhau khi demo.

## Cau truc thu muc
```text
BAI07/
  src/            ma nguon Java, khong package
  docs/           bao cao, phan cong, so lieu
  testdata/       tep thu nghiem
  received/       tep nhan duoc
  pom.xml         cau hinh Maven
  nbactions.xml   action NetBeans
  build.bat       bien dich bang javac
  run-*.bat       chay bang java
```

## Chay bang NetBeans
1. Mo NetBeans.
2. Chon `File -> Open Project`.
3. Chon thu muc `BAI07`.
4. Bam `Clean and Build`.
5. Chuot phai project -> `Custom` -> chon action.
6. Doi IP/tham so trong `Properties -> Run -> Arguments` neu can.

Action goi y:
- `TCP Receiver`: `Main` voi args `--mode tcp-receiver --port 6020 --out received`
- `TCP Sender`: `Main` voi args `--mode tcp-sender --host 127.0.0.1 --port 6020 --file testdata/test50mb.bin`
- `UDP SW Receiver`: `Main` voi args `--mode udp-sw-receiver --port 6021 --out received`
- `UDP SW Sender`: `Main` voi args `--mode udp-sw-sender --host 127.0.0.1 --port 6021 --file testdata/test50mb.bin`
- `UDP GBN Receiver`: `Main` voi args `--mode udp-gbn-receiver --port 6021 --out received`
- `UDP GBN Sender`: `Main` voi args `--mode udp-gbn-sender --host 127.0.0.1 --port 6021 --file testdata/test50mb.bin`

## Chay bang CLI
```bat
build.bat
run-tcp-receiver.bat
run-tcp-sender.bat 127.0.0.1 6020 testdata\test50mb.bin
run-udp-sw-receiver.bat
run-udp-sw-sender.bat 127.0.0.1 6021 testdata\test50mb.bin
run-udp-gbn-receiver.bat
run-udp-gbn-sender.bat 127.0.0.1 6021 testdata\test50mb.bin
```

Hoac dung Maven:
```bash
mvn clean compile
mvn exec:java -Dexec.mainClass=Main -Dexec.args="--help"
```

## Trang thai hien tai
Day la khung du an. Cac lop sender/receiver dang la stub de 4 thanh vien cai dat logic.
Xem `docs/PHAN-CONG.md` de biet phan cong.

## Luu y demo
- Mo firewall cho cong 6020 TCP va 6021 UDP.
- Dung ZeroTier theo giai phap BAI04.
- Tao mat goi 15% bang clumsy tren Windows.
- Do so lieu o 0% va 15% mat goi.
- Ghi log CSV trong thu muc `docs/`.
