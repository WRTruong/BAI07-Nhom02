# HƯỚNG DẪN ĐO TRÊN HAI MÁY QUA ZEROTIER

Tài liệu này hướng dẫn chạy **3 lần cho mỗi chế độ × 2 mức mất gói** trên hai máy:

- Máy A: máy gửi (sender), máy ghi CSV `docs/measurements.csv`.
- Máy B: máy nhận (receiver).
- Ba chế độ: TCP, UDP stop-and-wait, UDP Go-Back-N.
- Hai mức: 0% (tắt Clumsy) và 15% (Clumsy Drop 15%).
- Tổng cộng: 18 lần truyền (6 trường hợp × 3 lần).

Có 2 script hỗ trợ:

- `measure-two-receiver.sh`: chạy trên máy B.
- `measure-two-sender.sh`: chạy trên máy A.

## 1. Chuẩn bị

### 1.1. ZeroTier và tên máy

1. Cài ZeroTier One trên cả hai máy và cho cả hai vào cùng một mạng ZeroTier.
2. Chạy `ipconfig` trên từng máy, tìm adapter **ZeroTier One**, ghi lại IPv4. Ví dụ:
   - Máy A (gửi): `10.228.165.5`
   - Máy B (nhận): `10.228.165.6` ← thay bằng IP thật.
3. Trên **máy A**, mở Notepad bằng quyền Administrator:

   ```text
   notepad C:\Windows\System32\drivers\etc\hosts
   ```

   Thêm dòng sau, thay IP bằng IP ZeroTier thật của máy B:

   ```text
   10.228.165.6 may-nhan
   ```

4. Kiểm tra trên máy A:

   ```bash
   ipconfig /flushdns
   ping may-nhan
   ```

### 1.2. Mở firewall trên máy B

Mở PowerShell bằng quyền Administrator trên **máy B** và chạy:

```powershell
New-NetFirewallRule -DisplayName "BAI07 TCP 6020" -Direction Inbound -Protocol TCP -LocalPort 6020 -Action Allow -Profile Any
New-NetFirewallRule -DisplayName "BAI07 UDP 6021" -Direction Inbound -Protocol UDP -LocalPort 6021 -Action Allow -Profile Any
```

### 1.3. Mã nguồn và tệp 50 MB

Cần chép thư mục `BAI07/BT03` hiện tại từ máy A sang máy B vì các commit mới chưa push lên GitHub. Sau đó build trên **cả hai máy**:

```bash
cd /c/duong-dan-cua-ban/BAI07/BT03
javac --release 17 -encoding UTF-8 -d out src/*.java
```

Trên **máy A**, kiểm tra tệp 50 MB:

```bash
ls -l testdata/test50mb.bin
```

Kích thước phải là `52428800`. Nếu chưa có:

```bash
mkdir -p testdata
head -c 52428800 /dev/urandom > testdata/test50mb.bin
```

Trên máy A và máy B, tạo thư mục cần thiết:

```bash
mkdir -p received/measure docs/logs
```

Kiểm tra CSV trên máy A trước khi đo: phải có đúng **1 dòng tiêu đề**:

```bash
wc -l docs/measurements.csv
```

## 2. Cấu hình Clumsy cho mức 15%

Chỉ bật Clumsy cho các lần đo **15%**. Tắt Clumsy hoàn toàn khi đo **0%**.

1. Chạy `clumsy.exe` bằng quyền **Administrator** trên **máy A (máy gửi)**.
2. Nhập bộ lọc:

   ```text
   (tcp.DstPort == 6020 or tcp.SrcPort == 6020 or udp.DstPort == 6021 or udp.SrcPort == 6021) and outbound
   ```

3. Chọn **Drop**, nhập **Chance = 15**, các ô khác bỏ trống.
4. Bấm **Start** trước khi chạy sender 15%.
5. Bấm **Stop** sau khi xong cả 3 chế độ ở 15%.

Nếu đặt Clumsy trên máy B thay vì máy A, đổi `outbound` thành `inbound`. Ghi rõ trong báo cáo: Clumsy đặt ở máy nào, dùng `outbound` hay `inbound`.

## 3. Chạy đo bằng script

Với mỗi trường hợp dưới đây:

1. Trên **máy B**, mở Git Bash và chạy lệnh receiver. Giữ terminal này mở.
2. Trên **máy A**, mở Git Bash và chạy lệnh sender.
3. Khi sender chạy xong 3 lần, quay lại terminal máy B và bấm `Ctrl+C`.
4. Chuyển sang trường hợp tiếp theo.

| Mức | Chế độ | Máy B (receiver) | Máy A (sender) |
|---|---|---|---|
| 0% | TCP | `bash measure-two-receiver.sh tcp 0` | `bash measure-two-sender.sh tcp 0` |
| 0% | UDP stop-and-wait | `bash measure-two-receiver.sh udp-sw 0` | `bash measure-two-sender.sh udp-sw 0` |
| 0% | UDP Go-Back-N | `bash measure-two-receiver.sh udp-gbn 0` | `bash measure-two-sender.sh udp-gbn 0` |
| 15% | TCP | `bash measure-two-receiver.sh tcp 15` | `bash measure-two-sender.sh tcp 15` |
| 15% | UDP stop-and-wait | `bash measure-two-receiver.sh udp-sw 15` | `bash measure-two-sender.sh udp-sw 15` |
| 15% | UDP Go-Back-N | `bash measure-two-receiver.sh udp-gbn 15` | `bash measure-two-sender.sh udp-gbn 15` |

Lưu ý khi dùng script:

- Chạy `cd` vào thư mục `BAI07/BT03` trên từng máy trước khi chạy script.
- Script sender tự ghi vào `docs/measurements.csv` trên máy A và lưu log vào `docs/logs/`.
- Script receiver lưu log vào `docs/logs/` trên máy B.
- Với mức 15%, script sender dừng lại chờ bạn bấm Enter. Hãy bật Clumsy **Start** trước rồi mới bấm Enter.
- Nếu đặt Clumsy trên máy B, bật Clumsy trước khi chạy sender; script receiver không tự bật Clumsy.
- Receiver không dùng `--once`, nên nó chờ đủ 3 lần gửi. Chỉ bấm `Ctrl+C` sau khi sender xong 3 lần.
- Không thay đổi `--window 8` và timeout giữa các lần đo. Script sender dùng timeout UDP mặc định **500 ms**.

Muốn đổi timeout UDP cho cả đợt đo (ví dụ 200 ms nếu RTT nhỏ hơn 100 ms):

```bash
bash measure-two-sender.sh udp-sw 0 3 1 200
bash measure-two-sender.sh udp-gbn 0 3 1 200
```

Nếu truyền lỗi ở một lần, script sender dừng và in lệnh chạy lại từ lần bị lỗi. Ví dụ chạy lại từ lần 2:

```bash
bash measure-two-sender.sh udp-sw 15 3 2 500
```

## 4. Lệnh thủ công tương đương

Nếu không dùng script, có thể chạy trực tiếp các lệnh sau. Trên **cả hai máy**, đặt `LOSS=0` hoặc `LOSS=15` trước khi chạy lệnh. Trên máy A dùng chung một giá trị timeout, ví dụ:

```bash
LOSS=0       # đổi thành 15 khi đo mức 15%
TIMEOUT=500  # đặt trên máy A
```

### 4.1. TCP

Trên máy B:

```bash
java -cp out Main --mode tcp-receiver --port 6020 --out received/measure/tcp-${LOSS}
```

Trên máy A:

```bash
for i in 1 2 3; do
  java -cp out Main --mode tcp-sender --host may-nhan --port 6020 \
    --file testdata/test50mb.bin --loss "$LOSS" --csv docs/measurements.csv
done
```

### 4.2. UDP stop-and-wait

Trên máy B:

```bash
java -cp out Main --mode udp-sw-receiver --port 6021 \
  --out received/measure/udp-sw-${LOSS} --simulate-loss 0
```

Trên máy A:

```bash
for i in 1 2 3; do
  java -cp out Main --mode udp-sw-sender --host may-nhan --port 6021 \
    --file testdata/test50mb.bin --timeout "$TIMEOUT" --loss "$LOSS" \
    --csv docs/measurements.csv
done
```

### 4.3. UDP Go-Back-N

Trên máy B:

```bash
java -cp out Main --mode udp-gbn-receiver --port 6021 \
  --out received/measure/udp-gbn-${LOSS} --simulate-loss 0
```

Trên máy A:

```bash
for i in 1 2 3; do
  java -cp out Main --mode udp-gbn-sender --host may-nhan --port 6021 \
    --file testdata/test50mb.bin --window 8 --timeout "$TIMEOUT" --loss "$LOSS" \
    --csv docs/measurements.csv
done
```

## 5. Kiểm tra sau khi đo

Trên **máy A**:

```bash
wc -l docs/measurements.csv
grep -c '"OK"' docs/measurements.csv
grep -o '"tcp"\|"udp-sw"\|"udp-gbn"' docs/measurements.csv | sort | uniq -c
```

Kết quả đúng:

- `docs/measurements.csv` có **19 dòng**: 1 dòng tiêu đề + 18 dòng kết quả.
- Có **18** dòng `"OK"`.
- Mỗi mode `tcp`, `udp-sw`, `udp-gbn` xuất hiện **6 lần** (3 lần 0% + 3 lần 15%).

Trên **máy B**:

```bash
ls -l received/measure/*/test50mb.bin
```

Phải có 6 tệp, mỗi tệp `52428800` byte.

Ghi chú:

- Nếu một lần chạy lỗi, chương trình không ghi dòng `FAIL` vào CSV. Chạy lại đúng lần đó để đủ 18 dòng.
- Với các lần 15% dùng Clumsy, cột `actual_loss_percent` trong CSV để trống. Trong báo cáo ghi mức mất gói là **15% theo cấu hình Clumsy**.
- Nên chụp ảnh màn hình sender, receiver và Clumsy để làm minh chứng báo cáo.
- Các ô cần điền trong báo cáo khung: `docs/BAO-CAO.md` và `BAI07/BAI07-NHOM02.docx`.
