# PHAN CONG NHOM 02 - BAI07-BT03

## Thong tin chung
- De bai: BT03 - Truyen tep TCP so voi UDP tin cay
- Ma nhom: 02
- Cong TCP: 6020
- Cong UDP: 6021
- Magic: G021
- Ti le mat goi gia lap: 15%

## Phan cong 4 thanh vien

### Thanh vien 1 - Che do TCP
Phu trach:
- `TcpFileSender.java`
- `TcpFileReceiver.java`
- Gui ten tep, kich thuoc, noi dung, checksum SHA-256.
- Kiem tra checksum o ben nhan.
- Viet huong dan chay TCP trong README.

San pham:
- Code TCP hoan chinh.
- Anh chup ket qua truyen tep.
- So lieu thoi gian truyen TCP.

### Thanh vien 2 - UDP stop-and-wait
Phu trach:
- `UdpStopAndWaitSender.java`
- `UdpStopAndWaitReceiver.java`
- Chia tep thanh goi co so thu tu.
- Gui 1 goi, cho ACK, timeout thi gui lai.
- Loai bo goi trung o ben nhan.

San pham:
- Code UDP stop-and-wait.
- Anh chup log ACK/timeout.
- So lieu thong luong UDP stop-and-wait.

### Thanh vien 3 - UDP Go-Back-N
Phu trach:
- `UdpGoBackNSender.java`
- `UdpGoBackNReceiver.java`
- Cua so truot Go-Back-N.
- Gui lai tu goi bi mat khi timeout.
- Cau hinh kich thuoc cua so.

San pham:
- Code UDP sliding window.
- Anh chup log cua so truot.
- So lieu thong luong UDP sliding window.

### Thanh vien 4 - Do so lieu, giao dien, bao cao
Phu trach:
- `MeasurementLogger.java`
- Giao dien Swing/console.
- Huong dan dung clumsy de tao mat goi 15%.
- Ghi log CSV va lap bieu do.
- Hoan thien bao cao va checklist demo.

San pham:
- File CSV so lieu.
- Bieu do so sanh TCP/UDP.
- Bao cao `BAI07-NHOM02.docx`.
- Video demo.

## Lich lam viec goi y
1. Tuan 1: hoan thanh khung va code co ban.
2. Tuan 2: do so lieu o 0% mat goi.
3. Tuan 3: do so lieu o 15% mat goi bang clumsy.
4. Tuan 4: viet bao cao, quay video, luyen demo.
