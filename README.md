# BAI07 - BT03: Truyền tệp TCP so với UDP tin cậy

Nhóm 02. Đề bài: BT03.

## Thông tin nhóm
- Mã nhóm: 02
- Cổng TCP: 6020
- Cổng UDP: 6021
- Magic: G021
- Tỉ lệ mất gói giả lập: 15%
- Checksum: SHA-256
- Sliding window: Go-Back-N, kích thước mặc định 8, cấu hình bằng `--window`
- Kích thước mỗi gói dữ liệu UDP: 8192 byte
- Timeout ACK mặc định: 500 ms, cấu hình bằng `--timeout`

## Yêu cầu
- JDK 17 trở lên (nhóm dùng Java 17; đã build và chạy thử với JDK 22).
- Maven 3.8+ hoặc NetBeans 12+ (có thể build bằng `build.bat` / `javac`).
- Hai máy ở hai mạng vật lý khác nhau khi demo, kết nối qua ZeroTier.
- Clumsy 0.3 khi đo mất gói tầng mạng (0.3 dùng WinDivert, cần quyền Administrator).

## Trạng thái
Đã hoàn thiện cả 3 chế độ:
- TCP: gửi tên tệp, kích thước, nội dung, SHA-256; bên nhận kiểm tra checksum và trả `OK`/`FAIL`.
- UDP stop-and-wait: chia gói có số thứ tự, gửi 1 gói chờ ACK, timeout thì gửi lại, bên nhận loại gói trùng.
- UDP Go-Back-N: cửa sổ trượt cấu hình được, ACK lũy tiến, timeout gửi lại cả cửa sổ, fast retransmit giới hạn 1 lần cho mỗi `base`.
- Cả TCP và UDP đều có tên tệp, kích thước, SHA-256 và ghi CSV số liệu.
- UDP receiver có công tắc `--simulate-loss` để giả lập mất gói phục vụ kiểm thử cơ chế gửi lại.
- Có tùy chọn `--once` cho receiver để tự thoát sau một lần truyền, dùng khi đo tự động.
- Báo cáo khung: `docs/BAO-CAO.md` và `BAI07/BAI07-NHOM02.docx`; các ô `[.....]` chờ số liệu và hình ảnh đo trên hai máy.

## Cấu trúc thư mục
```text
BAI07/
  BT03/
    src/            mã nguồn Java, không package
    docs/           báo cáo, phân công, số liệu, log
    testdata/       tệp thử nghiệm (test50mb.bin không commit)
    received/       tệp nhận được (không commit)
    pom.xml         cấu hình Maven
    nbactions.xml   action NetBeans
    build.bat       biên dịch bằng javac
    run-*.bat       chạy nhanh trên Windows
    measure-local.sh  đo tự động 3 chế độ trên localhost (chỉ kiểm thử, không dùng làm số liệu chính thức)
```

## Định dạng gói tin

### TCP (luồng byte)
| Trường | Kích thước | Kiểu | Ý nghĩa |
|---|---:|---|---|
| Magic | 4 | ASCII | `G021` |
| Tên tệp | biến đổi | UTF-8 + `\n` | Tên tệp, không chứa `/`, `\`, xuống dòng |
| Kích thước | 8 | long | Số byte nội dung |
| Nội dung | kích thước | byte | Gửi theo từng khối tối đa 8192 byte |
| Checksum | 32 | byte | SHA-256 của toàn bộ tệp |
| Phản hồi | biến đổi | UTF-8 + `\n` | `OK` hoặc `FAIL <lý do>` |

### UDP (datagram, big-endian)
Mỗi gói bắt đầu bằng header 13 byte:

| Trường | Kích thước | Kiểu | Ý nghĩa |
|---|---:|---|---|
| Magic | 4 | ASCII | `G021` |
| Seq | 4 | int | Số thứ tự gói |
| Type | 1 | byte | 0 = DATA, 1 = ACK, 2 = FIN, 3 = META |
| Length | 4 | int | Độ dài payload |
| Payload | Length | byte | Dữ liệu theo loại gói |

- `META` (seq = -1): `nameLen` (4 byte) + tên tệp UTF-8 + kích thước (8 byte) + SHA-256 (32 byte). Receiver ACK seq = -1.
- `DATA` (seq = 0..N-1): một khối tối đa 8192 byte. ACK mang seq của gói đã nhận đúng thứ tự gần nhất.
- `FIN` (seq = N): kết thúc dữ liệu. ACK của FIN chứa trạng thái `OK/FAIL`, số gói bị bỏ và số gói đã nhận (dùng cho thống kê khi bật `--simulate-loss`).
- Gói sai magic/định dạng bị loại bỏ và ghi log ở receiver.

## Chạy bằng CLI

Build:

```bat
build.bat
```

Hoặc:

```bash
javac --release 17 -encoding UTF-8 -d out src/*.java
```

Chạy localhost (3 chế độ, tệp 50 MB):

```bash
java -cp out Main --mode tcp-receiver --port 6020 --out received
java -cp out Main --mode tcp-sender --host localhost --port 6020 --file testdata/test50mb.bin --loss 0 --csv docs/measurements.csv

java -cp out Main --mode udp-sw-receiver --port 6021 --out received
java -cp out Main --mode udp-sw-sender --host localhost --port 6021 --file testdata/test50mb.bin --loss 0 --csv docs/measurements.csv

java -cp out Main --mode udp-gbn-receiver --port 6021 --out received
java -cp out Main --mode udp-gbn-sender --host localhost --port 6021 --file testdata/test50mb.bin --window 8 --loss 0 --csv docs/measurements.csv
```

Hoặc dùng batch trên Windows:

```bat
run-tcp-receiver.bat
run-tcp-sender.bat localhost 6020 testdata\test50mb.bin 0

run-udp-sw-receiver.bat 0
run-udp-sw-sender.bat localhost 6021 testdata\test50mb.bin 0

run-udp-gbn-receiver.bat 0
run-udp-gbn-sender.bat localhost 6021 testdata\test50mb.bin 8 0
```

- `--loss` ở sender chỉ là nhãn ghi vào CSV; muốn mất gói thật thì bật Clumsy (hoặc `--simulate-loss` ở receiver để kiểm thử).
- `--simulate-loss <0..99>` ở UDP receiver bật công tắc giả lập mất gói trong ứng dụng.
- `--window <n>` ở Go-Back-N cấu hình kích thước cửa sổ.
- `--timeout <ms>` đổi thời gian chờ ACK.
- `--once` giúp receiver thoát sau một lần truyền.
- `--csv <file>` đổi tệp ghi số liệu.

## Chạy bằng NetBeans
1. Mở NetBeans.
2. Chọn `File -> Open Project`.
3. Chọn thư mục `BAI07/BT03`.
4. Bấm `Clean and Build`.
5. Chuột phải project -> `Custom` -> chọn action.
6. Đổi IP/tham số trong `Properties -> Run -> Arguments` nếu cần.

Action gợi ý:
- `TCP Receiver`: `Main` với args `--mode tcp-receiver --port 6020 --out received`
- `TCP Sender`: `Main` với args `--mode tcp-sender --host localhost --port 6020 --file testdata/test50mb.bin`
- `UDP SW Receiver`: `Main` với args `--mode udp-sw-receiver --port 6021 --out received`
- `UDP SW Sender`: `Main` với args `--mode udp-sw-sender --host localhost --port 6021 --file testdata/test50mb.bin`
- `UDP GBN Receiver`: `Main` với args `--mode udp-gbn-receiver --port 6021 --out received`
- `UDP GBN Sender`: `Main` với args `--mode udp-gbn-sender --host localhost --port 6021 --file testdata/test50mb.bin --window 8`

## Kết nối hai máy bằng tên miền
Đề bài yêu cầu server được truy cập bằng tên miền/tên máy trong VPN, không gõ trực tiếp IP. Cách làm:
1. Cả hai máy vào cùng mạng ZeroTier (ví dụ mạng của nhóm).
2. Thêm một dòng vào `C:\Windows\System32\drivers\etc\hosts` trên máy gửi:
   `10.x.y.z may-nhan` (thay bằng IP ZeroTier của máy nhận).
3. Chạy receiver trên máy nhận, rồi sender trên máy gửi với `--host may-nhan`.
4. Mở firewall Windows trên máy nhận cho TCP 6020 và UDP 6021.

Ví dụ sender trên máy gửi:
```bat
run-tcp-sender.bat may-nhan 6020 testdata\test50mb.bin 0
run-udp-sw-sender.bat may-nhan 6021 testdata\test50mb.bin 0
run-udp-gbn-sender.bat may-nhan 6021 testdata\test50mb.bin 8 0
```

## Đo số liệu
Số liệu chính thức phải đo trên hai máy ở hai mạng vật lý, kết nối qua ZeroTier. `docs/measurements.csv` hiện chỉ có dòng tiêu đề, chờ số liệu đo hai máy; các lần test localhost không dùng làm số liệu báo cáo.

Quy trình trên hai máy:
1. Build bằng `build.bat` hoặc `javac --release 17 -encoding UTF-8 -d out src/*.java` trên cả hai máy.
2. Trên máy nhận, chạy receiver TCP 6020 hoặc UDP 6021; thêm `--once` nếu chạy từng lần.
3. Trên máy gửi, chạy sender với `--host may-nhan` và `--csv docs/measurements.csv`.
4. Mỗi chế độ (TCP, UDP stop-and-wait, UDP Go-Back-N) chạy 3 lần ở mức 0% và 3 lần ở mức 15%.
5. Mức 0% tắt Clumsy; mức 15% bật Clumsy Drop 15% trên một máy, giữ bộ lọc cổng 6020/6021 và bỏ `loopback` khi đo hai máy.

### Bằng Clumsy (mất gói tầng mạng, dùng cho bảng so sánh)
1. Chạy `clumsy.exe` bằng quyền Administrator.
2. Filter:
   ```text
   (tcp.DstPort == 6020 or tcp.SrcPort == 6020 or udp.DstPort == 6021 or udp.SrcPort == 6021) and outbound and loopback
   ```
   Khi đo trên hai máy thật, bỏ `and loopback` (dùng `outbound` nếu đặt Clumsy trên máy gửi, hoặc `inbound` nếu đặt trên máy nhận) và giữ bộ lọc cổng.
3. Chọn `Drop`, `Chance = 15`, bấm `Start`.
4. Chạy đo tự động trên Git Bash (mỗi chế độ 3 lần, tệp 50 MB):
   ```bash
   ./measure-local.sh 15 3
   ```
5. Bấm `Stop` trên Clumsy.
6. Chạy lại mức 0%:
   ```bash
   ./measure-local.sh 0 3
   ```
Kết quả ghi vào `docs/measurements.csv`, log từng lần ở `docs/logs/`.
Lưu ý: trên cùng một máy, bộ lọc trên có thể làm Clumsy bỏ gói ở cả hai chiều; vì vậy tỉ lệ giao dịch phải gửi lại của UDP (retransmissions) có thể cao hơn 15% một chiều. Đây là hiện tượng bình thường và được ghi rõ trong báo cáo.

### Kiểm thử công tắc giả lập mất gói ở receiver
```bat
run-udp-sw-receiver.bat 15
run-udp-sw-sender.bat localhost 6021 testdata\test50mb.bin 15
```
hoặc:
```bat
run-udp-gbn-receiver.bat 15
run-udp-gbn-sender.bat localhost 6021 testdata\test50mb.bin 8 15
```
Sender nên dùng `--timeout 50` khi đo localhost để giảm thời gian chờ (có thể truyền qua CLI).

## Cột trong `docs/measurements.csv`
`timestamp,mode,loss_percent,file,bytes,elapsed_ms,mb_per_s,mbps,retransmissions,total_packets,actual_loss_percent,window,status,sha256`

- `elapsed_ms`, `mb_per_s`, `mbps`: thời gian và thông lượng đo bằng `System.nanoTime()` ở sender.
- `retransmissions`: số lần gửi lại (UDP); TCP để trống vì tầng giao vận tự gửi lại, ứng dụng không đếm được.
- `actual_loss_percent`: tỉ lệ gói bị bỏ thực tế khi bật `--simulate-loss` ở receiver; để trống khi đo bằng Clumsy.
- `window`: 1 với stop-and-wait, kích thước cửa sổ với Go-Back-N, để trống với TCP.

## Ghi chú
- Chỉ ghi số liệu khi `status=OK` và SHA-256 khớp.
- Báo cáo khung: `docs/BAO-CAO.md` và bản DOCX `../BAI07-NHOM02.docx`; bảng số liệu và biểu đồ sẽ điền sau khi đo hai máy.
- Phân công: `docs/PHAN-CONG.md`.
