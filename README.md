# Đề 06 (Nhóm A): Thời khoá biểu và phát hiện trùng lịch (Học phần AJP201)

Ứng dụng mạng nhiều máy khách quản lý **Thời khoá biểu và phát hiện trùng lịch** theo đúng chuẩn **Chương 1 -> Chương 6** học phần *Lập trình Java nâng cao (AJP201 - Trường Đại học Kiến trúc Đà Nẵng)*.

---

## 1. Cấu trúc gói & Mã nguồn (`src/`)

Mã nguồn được tổ chức theo quy ước tên miền đảo ngược `vn.dau.cntt.tkb` (Chương 6 - Trang 21):

- `vn.dau.cntt.tkb.model`
  - `ThuTrongTuan.java`: **Enum nâng cao** (Chương 6) mang dữ liệu thứ tự ngày, tên hiển thị tiếng Việt và hàm chuyển đổi dùng **biểu thức `switch` (`->`)**.
  - `KhungGio.java`: **Record** bất biến (Kỹ thuật bắt buộc Đề 06 & Chương 6) có hàm dựng gọn kiểm tra tiết học (`1..12`), cài đặt **phương thức `giaoNhau(KhungGio)`** và `Comparable<KhungGio>`.
  - `Phong.java`: Lớp thực thể phòng học bất biến, ghi đè đúng hợp đồng **`equals()` và `hashCode()`** (Chương 3 - Trang 23, 24) để làm khoá chính xác trong `Map<Phong, List<Lich>>`.
  - `Lich.java`: **Record** buổi học phần kèm các bộ so sánh **`Comparator` nhiều tiêu chí** (`comparing().thenComparing()`) và hàm đọc/ghi CSV.
- `vn.dau.cntt.tkb.exception`
  - `TrungLichException.java`: **Ngoại lệ tự định nghĩa** (`Custom Checked Exception` - Chương 6) trả về chi tiết lịch bị trùng và `Optional<KhungGio>` gợi ý khung giờ thay thế gần nhất.
- `vn.dau.cntt.tkb.service`
  - `QuanLyThoiKhoaBieu.java`: Lớp dịch vụ trung tâm lưu `Map<Phong, List<Lich>>`, xử lý **`synchronized` theo phòng** (canonical room lock), phát hiện trùng phòng/trùng giảng viên/trùng lớp bằng **`Stream.anyMatch`**, tìm phòng trống bằng `Stream.noneMatch`, thống kê bằng `Collectors.groupingBy`, gợi ý khung giờ thay thế gần nhất (Mục Mở rộng), và chạy **luồng nền xuất thời khoá biểu định kỳ** (`ScheduledExecutorService`).
- `vn.dau.cntt.tkb.server`
  - `ThoiKhoaBieuServer.java`: Máy chủ TCP đa luồng (`ServerSocket` + bể luồng `ExecutorService`).
  - `ClientHandler.java`: Xử lý giao thức văn bản TCP (`THEM`, `XEM`, `PHONGTRONG`, `THONGKE`, `HELP`, `QUIT`) trên từng kết nối trong khối `try-with-resources`.
- `vn.dau.cntt.tkb.client`
  - `ThoiKhoaBieuClient.java`: Máy khách TCP hỗ trợ cả chế độ menu tương tác bàn phím và kịch bản mô phỏng nhiều Khoa gửi lịch đồng thời (`CountDownLatch`).
- `vn.dau.cntt.tkb.Main`: Điểm vào chính của tệp `thoi-khoa-bieu.jar`.

---

## 2. Bảng đối chiếu Kỹ thuật bắt buộc (Rubric Mục 1.2 & Đề 06)

| Kỹ thuật bắt buộc | Vị trí trong mã nguồn | Giải thích mục đích sử dụng |
| :--- | :--- | :--- |
| **`record KhungGio` có phương thức giao nhau** | `model/KhungGio.java` | Lưu bất biến `(thu, tietBatDau, tietKetThuc)`; phương thức `giaoNhau(KhungGio)` kiểm tra `this.thu == other.thu && this.tietBatDau <= other.tietKetThuc && other.tietBatDau <= this.tietKetThuc`. |
| **`Map<Phong, List<Lich>>`** | `service/QuanLyThoiKhoaBieu.java` | Ánh xạ mỗi đối tượng `Phong` sang danh sách các lịch học đã xếp tại phòng đó. |
| **`Comparator` nhiều tiêu chí** | `model/KhungGio.java`, `model/Lich.java` | Ghép chuỗi `Comparator.comparing(...).thenComparing(...)` để sắp xếp thời khoá biểu theo Thứ -> Tiết bắt đầu -> Tiết kết thúc -> Phòng -> Lớp học phần. |
| **`anyMatch` (Streams API)** | `service/QuanLyThoiKhoaBieu.java` | Kiểm tra xem trong danh sách lịch của phòng hoặc giảng viên có lịch nào giao nhau (`giaoNhau`) với khung giờ mới hay không. |
| **`synchronized` theo phòng** | `service/QuanLyThoiKhoaBieu.java` | Khoá trên đối tượng `Phong` chuẩn hoá (`synchronized (phongChuan)`), giúp hai khoa thêm lịch vào 2 phòng khác nhau vẫn chạy song song, nhưng cùng thêm vào 1 phòng thì tuần tự hoá để phát hiện trùng 100% chính xác. |
| **Socket TCP đa luồng** | `server/ThoiKhoaBieuServer.java`, `server/ClientHandler.java` | `ServerSocket` lắng nghe kết nối và phân phối mỗi `Socket` máy khách vào bể luồng `ExecutorService` (`Executors.newFixedThreadPool(20)`). |
| **Luồng nền xuất TKB định kỳ** | `service/QuanLyThoiKhoaBieu.java` | `ScheduledExecutorService` tự động xuất thời khoá biểu ra tệp `data/thoi_khoa_bieu.csv` và `data/thoi_khoa_bieu_xuat.txt` mỗi 15 giây. |
| **`enum`, Ngoại lệ riêng, `Optional`, `try-with-resources`** | `ThuTrongTuan.java`, `TrungLichException.java`, `ClientHandler.java` | Đáp ứng đầy đủ ràng buộc kỹ thuật chung của Mục 1.2 và Chương 6. |
| **[Mở rộng] Gợi ý khung giờ thay thế gần nhất** | `service/QuanLyThoiKhoaBieu.java` | Khi phát hiện trùng, phương thức `goiYKhungGioThayTheGanNhat(...)` tự động quét tìm khung giờ trống cùng thời lượng gần nhất cho cả Phòng, Giảng viên và Lớp. |

---

## 3. Bảng lệnh Giao thức TCP tự định nghĩa

| Lệnh gửi từ Máy khách | Ý nghĩa | Phản hồi từ Máy chủ |
| :--- | :--- | :--- |
| `THEM\|MaKhoa\|MaLop\|TenMon\|MaPhong\|GiangVien\|Thu\|TietBD\|TietKT` | Đăng ký lịch học mới | `OK\|THEM_THANH_CONG\|...` hoặc `CONFLICT\|<LOAI_TRUNG>\|...` kèm khung giờ gợi ý |
| `XEM\|PHONG\|<MaPhong>` | Xem thời khoá biểu của một phòng | `OK\|XEM_PHONG\|...` danh sách đã sắp xếp |
| `XEM\|LOP\|<MaLop>` | Xem thời khoá biểu của một lớp học phần | `OK\|XEM_LOP\|...` danh sách đã sắp xếp |
| `XEM\|GV\|<TenGiangVien>` | Xem thời khoá biểu theo giảng viên | `OK\|XEM_GV\|...` danh sách đã sắp xếp |
| `XEM\|ALL` | Xem toàn bộ thời khoá biểu toàn trường | `OK\|XEM_ALL\|...` |
| `PHONGTRONG\|Thu\|TietBD\|TietKT` | Tìm các phòng đang trống ở khung giờ chỉ định | `OK\|PHONG_TRONG\|...` danh sách phòng trống |
| `THONGKE` | Thống kê công suất phòng, số buổi theo khoa & GV bằng Streams | `OK\|THONG_KE\|...` |
| `HELP` / `QUIT` | Xem bảng trợ giúp hoặc đóng kết nối | `OK\|HELP\|...` hoặc `BYE\|...` |

*(Mỗi lượt phản hồi từ máy chủ kết thúc bằng dòng đánh dấu `<<END>>`).*

---

## 4. Hướng dẫn biên dịch, đóng gói JAR và chạy ngay

### Cách 1: Chạy bằng tệp kịch bản tự động trên Windows (`run.bat`)
```bat
.\run.bat demo
.\run.bat server
.\run.bat client
```

### Cách 2: Biên dịch và đóng gói `jar` thủ công theo chuẩn Chương 6 (Trang 23)
```powershell
# 1. Biên dịch mã nguồn vào thư mục out/
javac -encoding UTF-8 -d out src/vn/dau/cntt/tkb/*.java src/vn/dau/cntt/tkb/model/*.java src/vn/dau/cntt/tkb/exception/*.java src/vn/dau/cntt/tkb/service/*.java src/vn/dau/cntt/tkb/server/*.java src/vn/dau/cntt/tkb/client/*.java

# 2. Đóng gói thành tệp JAR thực thi
jar --create --file thoi-khoa-bieu.jar --main-class vn.dau.cntt.tkb.Main -C out .

# 3a. Chạy kịch bản Demo tự động (khởi động máy chủ + bắn đa luồng 4 máy khách + in thống kê + xuất tệp)
java -jar thoi-khoa-bieu.jar demo

# 3b. Hoặc mở 2 cửa sổ dòng lệnh để chạy Máy chủ và Máy khách riêng biệt:
java -jar thoi-khoa-bieu.jar server 5006
java -jar thoi-khoa-bieu.jar client localhost 5006
```
