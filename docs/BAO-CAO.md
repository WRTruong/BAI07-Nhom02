**KHOA CÔNG NGHỆ THÔNG TIN**

# BÀI 07 – SOCKET

## BÁO CÁO BÀI TẬP NHÓM

### Đề BT03 – Truyền tệp: TCP so với UDP tin cậy

Nhóm: 02     Lớp: [.....]

> *Bản khung: các ô [.....] chờ số liệu, hình ảnh và thông tin đo trên hai máy. Chưa điền số liệu test localhost.*

### Thông tin bài làm

| Nội dung | Giá trị |
| --- | --- |
| Cổng TCP | 6020 |
| Cổng UDP | 6021 |
| Magic định danh gói | G021 |
| Tỉ lệ mất gói giả lập | 15% |
| Tệp đo | testdata/test50mb.bin – 52.428.800 byte (50 MB) |
| Checksum | SHA-256 |
| UDP – kích thước dữ liệu mỗi gói | 8.192 byte |
| Go-Back-N – cửa sổ | Mặc định 8; cấu hình bằng --window |
| Timeout chờ ACK khi đo | [.....] ms (mặc định trong code: 500 ms) |
| Kho mã nguồn | https://github.com/WRTruong/BAI07-Nhom02 |
| Video demo | [.....] |

| STT | Họ và tên | Vai trò | Module / công việc chính | Tỉ lệ (%) | Xác nhận |
| --- | --- | --- | --- | --- | --- |
| 1 | [.....] | Nhóm trưởng | TCP, tích hợp, UDP, logger, đo số liệu, báo cáo, demo | [.....] | [.....] |
| 2 | Hòa | Thành viên | UDP stop-and-wait | [.....] | [.....] |
| 3 | Nghi | Thành viên | UDP Go-Back-N | [.....] | [.....] |
| 4 | Phượng | Thành viên | Logger, giao diện, báo cáo | [.....] | [.....] |

## YÊU CẦU 1 – TRIỂN KHAI ỨNG DỤNG

### 1.1. Giải pháp kết nối liên mạng và sơ đồ logic mạng

Nhóm dùng ZeroTier One để đưa hai máy vào chung một mạng ảo. Máy Trưởng đã cài ZeroTier, có IP ZeroTier 10.228.165.5 và IP Wi-Fi 192.168.2.15. Máy Hòa dùng IP ZeroTier [.....], mạng [.....] (Wi-Fi/4G).

Máy gửi không nhập trực tiếp IP server. Máy gửi dùng --host may-nhan; tên may-nhan được khai báo trong tệp hosts của hệ điều hành và trỏ tới IP ZeroTier của máy nhận. Nhờ vậy ứng dụng chỉ làm việc với tên máy, còn ZeroTier lo định tuyến giữa hai mạng vật lý khác nhau.

Sơ đồ logic mạng:

```text
Máy A (Trưởng – gửi)                    Internet / ZeroTier                    Máy B (Hòa – nhận)
Wi-Fi: 192.168.2.15   --- ZeroTier 10.228.165.5 === VPN === [.....] --- [.....]

  Sender: --host may-nhan  --> TCP 6020 --> Receiver (ServerSocket / Socket)
                           --> UDP 6021 --> Receiver (DatagramSocket)

  Tệp hosts trên máy gửi:  [.....]  may-nhan
```

> **[Chèn Hình 1.1 – ảnh ipconfig/ip addr của máy A và Hình 1.2 – ảnh ipconfig/ip addr của máy B]**

> *Báo cáo này mới là bản khung. Các số liệu trong mục 2.1 chưa được đo trên hai máy; không dùng số liệu test localhost.*

### 1.2. Thiết kế giao thức ứng dụng

Ứng dụng dùng hai giao thức ứng dụng riêng: một giao thức trên TCP và một giao thức trên UDP. Mọi trường số nhiều byte dùng thứ tự byte lớn (big-endian, mặc định của Java ByteBuffer).

Bảng 1.1. Định dạng gói tin TCP

| Trường | Kích thước (byte) | Kiểu dữ liệu | Ý nghĩa |
| --- | --- | --- | --- |
| Magic | 4 | Chuỗi ASCII | Mã G021 để nhận diện giao thức |
| Tên tệp | Biến đổi | UTF-8 + ký tự xuống dòng | Tên tệp gốc; kết thúc bằng '\n' |
| Kích thước tệp | 8 | long | Số byte của tệp cần gửi |
| Nội dung tệp | Biến đổi | byte | Dữ liệu tệp; mỗi lần đọc tối đa 8.192 byte |
| Checksum | 32 | byte | SHA-256 của toàn bộ nội dung tệp |
| Phản hồi | Biến đổi | UTF-8 + ký tự xuống dòng | OK nếu khớp kích thước và SHA-256; FAIL kèm lý do nếu lỗi |

Bảng 1.2. Định dạng gói tin UDP

| Trường | Kích thước (byte) | Kiểu dữ liệu | Ý nghĩa |
| --- | --- | --- | --- |
| Magic | 4 | Chuỗi ASCII | Mã G021; gói sai magic bị bỏ và ghi log |
| Seq | 4 | int | Số thứ tự gói; -1 cho META; 0..N-1 cho DATA; N cho FIN |
| Type | 1 | byte | 0 = DATA, 1 = ACK, 2 = FIN, 3 = META |
| Length | 4 | int | Số byte của phần payload |
| Payload | Length | byte | Dữ liệu hoặc thông tin điều khiển |

- Gói META (Seq = -1): payload gồm nameLen (4 byte), tên tệp UTF-8, fileSize (8 byte) và SHA-256 (32 byte). Bên nhận trả ACK META (Seq = -1).
- Gói DATA: payload là một phần tệp, tối đa 8.192 byte. Seq tăng từ 0 tới N-1.
- Go-Back-N dùng ACK lũy tiến: ACK có Seq = nextSeq nghĩa là đã nhận đúng mọi gói nhỏ hơn nextSeq. Bên nhận loại gói trùng và gói đã nhận.
- Gói FIN (Seq = N): payload rỗng. ACK FIN chứa trạng thái kiểm tra và thống kê của bên nhận (số gói nhận, số gói trùng, số gói bị bỏ).
- Bên nhận ghi tệp vào tệp tạm .part, kiểm tra kích thước và SHA-256; chỉ đổi thành tên gốc khi khớp.

### 1.3. Giao diện và kết quả demo các chức năng

Ứng dụng dùng giao diện console. Chương trình in tiến độ theo phần trăm, thời gian, tốc độ MB/s và Mbps, mã SHA-256 và trạng thái OK/FAIL. Người dùng chọn chế độ bằng tham số dòng lệnh; các tệp run-*.bat tạo lệnh sẵn cho Windows.

| Chức năng | Cơ bản / Nâng cao | Trạng thái | Minh chứng (Hình) |
| --- | --- | --- | --- |
| TCP gửi tên tệp, kích thước, nội dung và kiểm tra SHA-256 | Cơ bản | Đã hoàn thiện | [.....] |
| UDP stop-and-wait: số thứ tự, ACK, timeout gửi lại, loại gói trùng | Cơ bản | Đã hoàn thiện | [.....] |
| Truy cập server bằng tên miền/tên máy trong VPN | Cơ bản | Đã hỗ trợ --host dạng tên máy | [.....] |
| UDP Go-Back-N: cửa sổ trượt, cấu hình --window | Nâng cao | Đã hoàn thiện | [.....] |
| Bên nhận có công tắc giả lập mất gói --simulate-loss | Nâng cao | Đã hoàn thiện | [.....] |
| Ghi CSV, thống kê thời gian, tốc độ, số lần gửi lại | Cơ bản | Đã hoàn thiện (docs/measurements.csv) | [.....] |

> *Ghi chú: trạng thái 'Đã hoàn thiện' là kết quả kiểm thử chức năng trong lúc phát triển. Hình minh chứng và số liệu chính thức sẽ được bổ sung sau khi chạy hai máy.*

### 1.4. Thách thức kỹ thuật và cách giải quyết

- Truyền metadata trên UDP: cần gửi tên tệp, kích thước và SHA-256 trước dữ liệu. Nhóm tách thành gói META riêng với Seq = -1 và ACK META Seq = -1 để không nhầm với ACK dữ liệu Seq = 0.
- Go-Back-N gửi lại quá nhiều khi bật fast retransmit: ACK trùng cũ kích hoạt lại liên tục. Nhóm thêm cờ retransmittedForBase để mỗi vị trí base chỉ fast retransmit một lần; các lần sau dựa vào timeout. Số lần gửi lại giảm rõ rệt so với bản đầu.
- Kết nối TCP bị timeout khi bắt tay dưới mất gói cao: nhóm thêm connectWithRetry, thử kết nối tối đa 3 lần, mỗi lần chờ 15 giây.
- Bên nhận có thể chờ mãi khi bên gửi dừng: TCP receiver đặt read timeout 60 giây; UDP receiver có --once để thoát sau một lần truyền. Nếu ACK FIN bị mất, bên nhận lưu ACK FIN gần nhất và gửi lại khi nhận FIN trùng; với --once, bên nhận chờ thêm 3 giây trước khi thoát.
- Toàn vẹn dữ liệu: ghi tệp tạm .part, kiểm tra kích thước và SHA-256 trước khi đổi tên. Tên tệp có ký tự đường dẫn hoặc '..' bị từ chối.
- Clumsy trên loopback từng gây reset kết nối TCP khi truyền tệp lớn. Nhóm dừng dùng loopback làm số liệu chính thức; số liệu đo sẽ lấy trên hai máy qua ZeroTier.

### 1.5. Giải thích mã nguồn

| Lớp / phương thức | Chức năng | Thành viên viết |
| --- | --- | --- |
| AppConfig | Hằng số dùng chung: cổng, magic G021, kích thước gói, checksum | Trưởng |
| Protocol | Đóng/gói META, mã hóa/giải mã, kiểm tra magic, chuỗi kết thúc | Trưởng |
| UdpPacket | Đóng gói/đọc gói UDP 13 byte header | Trưởng |
| UdpTransfer | Gửi một gói và chờ ACK, xử lý timeout | Trưởng |
| UdpReceiverCore | Nhận UDP dùng chung, lưu tệp tạm, kiểm tra SHA-256, giả lập mất gói | Trưởng |
| UdpStopAndWaitSender / Receiver | Giao thức UDP stop-and-wait | Trưởng |
| UdpGoBackNSender / Receiver | Giao thức UDP Go-Back-N với cửa sổ cấu hình | Trưởng |
| TcpFileSender / TcpFileReceiver | Gửi/nhận tệp qua TCP, kiểm tra SHA-256, phản hồi OK/FAIL | Trưởng |
| StreamUtil, ChecksumUtil, FileUtil | Đọc/ghi luồng, tính SHA-256, kiểm tra tệp và tên tệp | Trưởng |
| MeasurementLogger | Ghi kết quả đo vào CSV UTF-8 | Trưởng |
| Main | Phân tích tham số dòng lệnh, chọn chế độ chạy | Trưởng |

Mã nguồn dùng các lớp chuẩn của Java: ServerSocket, Socket, DatagramSocket, DatagramPacket, InetAddress, InetSocketAddress, MessageDigest (SHA-256), BufferedInputStream, BufferedOutputStream, Files, Paths, System.nanoTime và ThreadLocalRandom. Không dùng thư viện ngoài.

---

## YÊU CẦU 2 – ĐO HIỆU NĂNG VÀ PHÂN TÍCH

### 2.1. Số liệu đo

Điều kiện đo (điền sau khi chạy hai máy):

- Ngày giờ đo: [.....]
- Máy gửi (A): tên máy [.....]; mạng vật lý [.....]; IP [.....]; IP ZeroTier [.....].
- Máy nhận (B): tên máy [.....]; mạng vật lý [.....]; IP [.....]; IP ZeroTier [.....].
- Tên server dùng khi gửi: may-nhan (khai báo trong hosts trỏ tới IP ZeroTier của máy B).
- Tệp gửi: testdata/test50mb.bin, 52.428.800 byte.
- Số lần đo: 3 lần cho mỗi trường hợp (3 chế độ × 2 mức mất gói).
- Mức mất gói: 0% (tắt Clumsy) và 15% (Clumsy Drop 15%, bật tại [.....], bộ lọc TCP 6020 và UDP 6021).
- Tham số UDP khi đo: timeout [.....] ms; Go-Back-N window [.....].

Bảng 2.1. Thông lượng và thời gian truyền tệp 50 MB (điền trung bình 3 lần; ghi nhỏ nhất – lớn nhất trong ngoặc)

| Chỉ số (đơn vị) | TCP – 0% | UDP SW – 0% | UDP GBN – 0% | TCP – 15% | UDP SW – 15% | UDP GBN – 15% |
| --- | --- | --- | --- | --- | --- | --- |
| Thời gian truyền (s) | [.....] | [.....] | [.....] | [.....] | [.....] | [.....] |
| Thông lượng (MB/s) | [.....] | [.....] | [.....] | [.....] | [.....] | [.....] |
| Thông lượng (Mbps) | [.....] | [.....] | [.....] | [.....] | [.....] | [.....] |
| Số lần gửi lại | — | [.....] | [.....] | — | [.....] | [.....] |
| Tỉ lệ gửi lại (%) | — | [.....] | [.....] | — | [.....] | [.....] |
| Tỉ lệ mất gói thực tế (%) | 0 | [.....] | [.....] | [.....] | [.....] | [.....] |

> *UDP SW = UDP stop-and-wait; UDP GBN = UDP Go-Back-N. Mỗi lần gửi 50 MB gồm 6.400 gói dữ liệu (8.192 byte/gói). TCP không có cột gửi lại vì tầng vận tải tự xử lý và ứng dụng không đếm được.*

> **[Chèn Hình 2.1 – biểu đồ cột thông lượng trung bình (MB/s) của 3 chế độ ở 0% và 15%]**

> **[Chèn Hình 2.2 – ảnh Wireshark gói UDP có magic G021; Hình 2.3 – ảnh TCP Retransmission khi bật 15%]**

### 2.2. Lựa chọn giao thức cho từng chức năng

| Chức năng | Giao thức | Lý do (dẫn số liệu bảng 2.1) | Nếu đổi sang giao thức kia thì sao? |
| --- | --- | --- | --- |
| Truyền tệp 50 MB cần đủ dữ liệu, đúng thứ tự và đúng nội dung | TCP | TCP đạt [.....] MB/s ở 0% và [.....] MB/s ở 15%. UDP stop-and-wait đạt [.....] và [.....] MB/s; UDP Go-Back-N đạt [.....] và [.....] MB/s nhưng phải gửi lại [.....] lần ở 15%. TCP cho kết quả ổn định và cần ít mã hơn. | Nếu dùng UDP không tin cậy: có thể nhanh hơn ở 0% nhưng mất gói là mất dữ liệu. Muốn chắc phải tự làm ACK, timeout, cửa sổ và checksum; nhóm đã làm điều này với UDP stop-and-wait và Go-Back-N. |
| Truyền thời gian thực/streaming (giả định mở rộng) | UDP | Dữ liệu cũ không còn giá trị; mất gói chỉ làm giảm chất lượng tức thời. Không nên chờ gửi lại từng gói như stop-and-wait. | Đổi sang TCP sẽ gặp head-of-line blocking: một gói mất làm các gói sau phải chờ, tăng độ trễ. Đổi lại TCP bảo đảm đủ dữ liệu. |

> *Ứng dụng của bài hiện chỉ có chức năng truyền tệp. Dòng streaming là đánh giá mở rộng để trả lời câu hỏi 2.*

### 2.3. Trả lời câu hỏi phân tích

**Câu 1. Lập bảng thông lượng (MB/s) của TCP, UDP stop-and-wait và UDP cửa sổ trượt ở mức 0% và 15%. Vì sao kết quả như vậy?**

Bảng thông lượng: dùng bảng 2.1 (điền sau khi đo hai máy). Khi có số liệu, điền các câu nhận xét theo mẫu:

- Ở mức 0%: TCP đạt [.....] MB/s, UDP stop-and-wait đạt [.....] MB/s, UDP Go-Back-N đạt [.....] MB/s. Chênh lệch chủ yếu do stop-and-wait chỉ gửi một gói rồi chờ ACK, còn Go-Back-N gửi nhiều gói trong cửa sổ. TCP có cơ chế cửa sổ và kiểm soát tắc nghẽn trong nhân hệ điều hành.
- Ở mức 15%: TCP đạt [.....] MB/s, UDP stop-and-wait đạt [.....] MB/s, UDP Go-Back-N đạt [.....] MB/s. Stop-and-wait chậm vì mỗi lần mất gói hoặc mất ACK phải chờ hết timeout rồi gửi lại, trong khi thời gian truyền mỗi gói rất nhỏ so với timeout.
- Go-Back-N nhanh hơn stop-and-wait vì gửi liên tục tối đa window gói. Tuy nhiên khi một gói mất, bên nhận loại các gói đến sau và bên gửi phải gửi lại cả cửa sổ. Vì vậy số lần gửi lại và tỉ lệ gửi lại của Go-Back-N cao hơn số gói bị mất thực tế.
- TCP thường cho thông lượng cao và ổn định nhất vì nhân hệ điều hành tự gửi lại, điều chỉnh cửa sổ và phân mảnh phù hợp đường truyền. Ứng dụng không phải tự cài đặt các cơ chế này.
- Kết quả thực tế còn phụ thuộc RTT, timeout, kích thước cửa sổ, tốc độ mạng, hướng Clumsy bỏ gói và tải máy khi đo. Ghi rõ các tham số này ở mục 2.1.

**Câu 2. Trong trường hợp nào nên tự xây dựng tin cậy trên UDP thay vì dùng TCP (ví dụ QUIC)?**

Nên cân nhắc tự xây dựng cơ chế tin cậy trên UDP khi ứng dụng cần chủ động kiểm soát thời gian và thứ tự xử lý, hoặc cần các khả năng mà TCP không cung cấp tốt:

- Dữ liệu thời gian thực: gọi thoại, video, game. Mất gói muộn không còn giá trị; chờ gửi lại làm tăng độ trễ. Ứng dụng có thể bỏ qua gói mất hoặc che lỗi thay vì chặn toàn bộ luồng.
- Nhiều luồng dữ liệu độc lập trên cùng một kết nối. TCP bị head-of-line blocking cho cả kết nối; QUIC chạy trên UDP, tách nhiều stream nên mất gói ở một stream không chặn các stream khác.
- Thiết lập kết nối nhanh và bảo mật: QUIC gộp bắt tay vận tải và mã hóa TLS, hỗ trợ 0-RTT cho kết nối lặp lại; TCP cần bắt tay riêng và nhiều vòng hơn.
- Truyền một chiều hoặc broadcast/multicast: UDP hỗ trợ tự nhiên; TCP chỉ là kết nối hai đầu, không multicast.
- Ứng dụng cần thuật toán kiểm soát tắc nghẽn riêng cho mạng không dây/tuyến đặc biệt, hoặc cần ghép nhiều kênh để tăng thông lượng.

Tuy nhiên, tự xây dựng tin cậy trên UDP không miễn phí. Nhóm đã phải tự làm metadata, số thứ tự, ACK, timeout, cửa sổ và checksum cho UDP. Khi đo ở 15%, UDP stop-and-wait rất chậm còn Go-Back-N phải gửi lại nhiều gói ([.....]). Với bài truyền tệp cần đủ byte và đúng nội dung, TCP vẫn là lựa chọn đơn giản và hiệu quả hơn. QUIC phù hợp khi cần nhiều stream, độ trễ thấp và kiểm soát tắc nghẽn hiện đại; QUIC vẫn cài đặt tin cậy, kiểm soát tắc nghẽn và mã hóa trên nền UDP.

## KẾT LUẬN

- Nhóm đã hoàn thiện mã nguồn TCP, UDP stop-and-wait và UDP Go-Back-N; đã kiểm thử chức năng và kiểm tra SHA-256 trong lúc phát triển.
- Báo cáo này là bản khung. Số liệu chính thức chưa được điền vì chưa đo trên hai máy.
- Việc cần làm trước khi nộp: đo 3 lần cho mỗi trường hợp trên hai máy qua ZeroTier (0% và 15%), điền bảng 2.1, vẽ biểu đồ, chèn ảnh ipconfig/Wireshark, quay video demo và điền tên, tỉ lệ đóng góp, xác nhận của từng thành viên.

### Danh mục cần điền khi đo hai máy

| Hạng mục | Trạng thái |
| --- | --- |
| Số liệu 3 lần × 3 chế độ × 2 mức mất gói trong docs/measurements.csv | Chưa đo |
| Bảng 2.1 (thời gian, MB/s, Mbps, gửi lại, mất gói thực tế) | Chờ số liệu |
| Biểu đồ cột thông lượng (Hình 2.1) | Chờ số liệu |
| Ảnh ipconfig/ip addr hai máy (Hình 1.1, 1.2) | Chờ chụp |
| Ảnh log/IP/Wireshark minh chứng (Hình 1.3–1.7, 2.2–2.3) | Chờ chụp |
| Video demo | Chờ quay |
| Tên, tỉ lệ đóng góp và xác nhận thành viên | Chờ điền |
| Link video demo | Chờ điền |
