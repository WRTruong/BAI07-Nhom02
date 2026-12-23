# PHÂN CÔNG NHÓM 02 - BAI07-BT03

## Thông tin chung
- Đề bài: BT03 - Truyền tệp TCP so với UDP tin cậy
- Mã nhóm: 02
- Cổng TCP: 6020
- Cổng UDP: 6021
- Magic: G021
- Tỉ lệ mất gói giả lập: 15%

## Điều kiện thực tế
- Chỉ Trưởng (thành viên 1) và Hòa (thành viên 2) có hai máy có thể kết nối, đo số liệu và demo.
- Nghi (thành viên 3) và Phượng (thành viên 4) bận, nên làm song song nhưng khối lượng ít hơn.
- Trưởng và Hòa làm phần nền, tích hợp, đo số liệu và demo chính.
- Nghi và Phượng bàn giao code/tài liệu để Trưởng và Hòa ghép vào hệ thống.

## Phân công 4 thành viên

### 1. Trưởng - Phụ trách chính TCP, tích hợp, đo số liệu, demo
Phụ trách:
- `TcpFileSender.java`
- `TcpFileReceiver.java`
- Gửi tên tệp, kích thước, nội dung, checksum SHA-256.
- Kiểm tra checksum ở bên nhận.
- Chốt và cập nhật `AppConfig`, `Protocol`, `Main`.
- Tích hợp code của các thành viên.
- Hướng dẫn chạy TCP trong README.

Công việc làm trước và làm nhiều hơn:
- Hoàn thiện TCP trước để có chế độ chạy ổn định.
- Chốt định dạng gói tin và cổng với Hòa.
- Chạy thử trên `localhost`.
- Đo TCP ở 0% và 15% mất gói trên hai máy.
- Hỗ trợ Nghi ghép Go-Back-N và hỗ trợ Phượng lấy số liệu.
- Demo TCP và demo tổng thể cùng Hòa.

Sản phẩm:
- Code TCP hoàn chỉnh.
- Log CSV và ảnh chụp kết quả truyền TCP.
- Số liệu thời gian truyền TCP ở 0% và 15%.
- Bản tích hợp cuối cùng của dự án.

### 2. Hòa - Phụ trách UDP stop-and-wait, đo số liệu, demo
Phụ trách:
- `UdpStopAndWaitSender.java`
- `UdpStopAndWaitReceiver.java`
- Chia tệp thành gói có số thứ tự.
- Gửi 1 gói, chờ ACK, timeout thì gửi lại.
- Loại bỏ gói trùng ở bên nhận.
- Chốt định dạng gói UDP/ACK với Nghi.

Công việc làm trước và làm nhiều hơn:
- Hoàn thiện UDP stop-and-wait trước.
- Chạy thử trên `localhost`.
- Đo UDP stop-and-wait ở 0% và 15% mất gói trên hai máy.
- Hỗ trợ Phượng ghi log CSV.
- Demo UDP stop-and-wait và demo tổng thể cùng Trưởng.

Sản phẩm:
- Code UDP stop-and-wait hoàn chỉnh.
- Log CSV và ảnh chụp log ACK/timeout.
- Số liệu thông lượng UDP stop-and-wait ở 0% và 15%.

### 3. Nghi - Phụ trách UDP Go-Back-N (khối lượng ít hơn, làm song song)
Phụ trách:
- `UdpGoBackNSender.java`
- `UdpGoBackNReceiver.java`
- Cửa sổ trượt Go-Back-N.
- Gửi lại từ gói bị mất khi timeout.
- Cấu hình kích thước cửa sổ.

Cách phối hợp:
- Làm song song với Trưởng và Hòa, nhưng khối lượng ít hơn.
- Dùng định dạng gói/ACK đã thống nhất với Hòa.
- Test trên `localhost`, bàn giao code và log sớm.
- Không bắt buộc demo trên hai máy; Trưởng và Hòa chạy đo Go-Back-N.

Sản phẩm:
- Code UDP Go-Back-N.
- Log kiểm tra cửa sổ trượt trên `localhost`.
- Hướng dẫn cấu hình kích thước cửa sổ.

### 4. Phượng - Logger, giao diện, báo cáo (khối lượng ít hơn, làm song song)
Phụ trách:
- `MeasurementLogger.java`
- Giao diện Swing/console.
- Hướng dẫn dùng Clumsy để tạo mất gói 15%.
- Ghi log CSV và lập biểu đồ.
- Hoàn thiện báo cáo và checklist demo.

Cách phối hợp:
- Làm song song với Trưởng và Hòa, nhưng khối lượng ít hơn.
- Làm logger, giao diện và hướng dẫn Clumsy từ sớm.
- Dùng số liệu do Trưởng và Hòa đo để vẽ biểu đồ, viết báo cáo.
- Không bắt buộc demo trên hai máy.

Sản phẩm:
- File CSV số liệu.
- Biểu đồ so sánh TCP/UDP.
- Báo cáo `BAI07-NHOM02.docx`.
- Checklist demo và video demo.

## Thứ tự làm việc
1. Trưởng và Hòa chốt `AppConfig`, `Protocol`, `Main`; Nghi và Phượng đọc và bắt đầu phần độc lập.
2. Trưởng làm TCP; Hòa làm UDP stop-and-wait; Nghi làm Go-Back-N; Phượng làm logger/giao diện/hướng dẫn Clumsy.
3. Trưởng và Hòa tích hợp code, chạy thử trên `localhost`.
4. Trưởng và Hòa chạy trên hai máy thật, đo 0% và 15% mất gói cho cả TCP, UDP stop-and-wait và Go-Back-N.
5. Phượng tổng hợp CSV, biểu đồ, báo cáo; Trưởng và Hòa demo, quay video.
6. Nghi bàn giao Go-Back-N sớm; nếu bận, Trưởng và Hòa hỗ trợ ghép code.

## Lịch làm việc 2 ngày (hôm nay và ngày mai)

### Ngày 1 - Hôm nay: hoàn thiện chức năng chính
- Trưởng: chốt `AppConfig`, `Protocol`, `Main`; hoàn thiện TCP sender/receiver; chạy thử `localhost`.
- Hòa: hoàn thiện UDP stop-and-wait sender/receiver; chạy thử `localhost`; chốt gói/ACK với Nghi.
- Nghi: hoàn thiện Go-Back-N cơ bản; test `localhost`; bàn giao code cho Trưởng/Hòa ghép.
- Phượng: hoàn thiện logger CSV, giao diện tối thiểu, hướng dẫn Clumsy.
- Cuối ngày 1: Trưởng và Hòa ghép code, kiểm tra build và truyền thử trên `localhost`.

### Ngày 2 - Ngày mai: đo số liệu, báo cáo, demo
- Sáng: Trưởng và Hòa kết nối hai máy, đo TCP và UDP ở 0% mất gói.
- Chiều sớm: Trưởng và Hòa bật Clumsy 15%, đo lại TCP và UDP.
- Chiều muộn: Phượng tổng hợp CSV, biểu đồ, báo cáo; Trưởng và Hòa quay video demo.
- Cuối ngày: cả nhóm kiểm tra checklist, push code và tài liệu lên Git.

## Ưu tiên khi thiếu thời gian
1. TCP và UDP stop-and-wait phải chạy được trên hai máy.
2. Phải có số liệu 0% và 15% mất gói cho TCP và UDP.
3. Go-Back-N ưu tiên chạy được trên `localhost`; nếu kịp thì đo trên hai máy.
4. Báo cáo, biểu đồ và video demo phải hoàn thành trong ngày 2.

## Bàn giao
- Trưởng: code TCP, log, số liệu TCP, bản tích hợp cuối.
- Hòa: code UDP stop-and-wait, log, số liệu UDP stop-and-wait.
- Nghi: code Go-Back-N, log test, hướng dẫn cấu hình cửa sổ.
- Phượng: logger, CSV, biểu đồ, báo cáo, checklist demo, video.
