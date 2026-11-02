package vn.dau.cntt.tkb.server;

import vn.dau.cntt.tkb.exception.TrungLichException;
import vn.dau.cntt.tkb.model.KhungGio;
import vn.dau.cntt.tkb.model.Lich;
import vn.dau.cntt.tkb.model.Phong;
import vn.dau.cntt.tkb.model.ThuTrongTuan;
import vn.dau.cntt.tkb.service.QuanLyThoiKhoaBieu;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Lớp ClientHandler (Chương 5 - Trang 22: Phục vụ từng kết nối máy khách trên một luồng riêng của bể luồng).
 *
 * BẢNG LỆNH GIAO THỨC TCP TỰ ĐỊNH NGHĨA (Yêu cầu báo cáo Mục 1.4 & Đề 06):
 * 1. THEM|MaKhoa|MaLop|TenMon|MaPhong|GiangVien|Thu|TietBD|TietKT
 *    - Thêm lịch học mới. Phát hiện trùng phòng / trùng giảng viên / trùng lớp và gợi ý khung giờ thay thế.
 * 2. XEM|PHONG|MaPhong
 *    - In thời khoá biểu theo phòng học (sắp theo Thứ -> Tiết -> Mã lớp).
 * 3. XEM|LOP|MaLop
 *    - In thời khoá biểu theo lớp học phần (sắp theo Mã lớp -> Thứ -> Tiết).
 * 4. XEM|GV|TenGiangVien
 *    - In thời khoá biểu của một giảng viên.
 * 5. XEM|ALL
 *    - In toàn bộ thời khoá biểu toàn trường.
 * 6. PHONGTRONG|Thu|TietBD|TietKT
 *    - Tìm tất cả các phòng còn trống trong khung giờ chỉ định.
 * 7. THONGKE
 *    - In thống kê công suất phòng, số buổi theo khoa, số tiết theo giảng viên bằng Streams.
 * 8. HELP / QUIT
 *    - Hướng dẫn cú pháp lệnh hoặc đóng kết nối.
 *
 * Quy ước phản hồi đa dòng:
 * Máy chủ gửi nội dung kết quả (một hoặc nhiều dòng) và luôn kết thúc bằng dòng đánh dấu `<<END>>`
 * để máy khách đọc trọn vẹn mọi dòng phản hồi mà không bị kẹt luồng.
 */
public class ClientHandler implements Runnable {
    public static final String DAU_KET_THUC = "<<END>>";

    private final Socket socket;
    private final QuanLyThoiKhoaBieu quanLy;
    private final int maPhienKhach;

    public ClientHandler(Socket socket, QuanLyThoiKhoaBieu quanLy, int maPhienKhach) {
        this.socket = socket;
        this.quanLy = quanLy;
        this.maPhienKhach = maPhienKhach;
    }

    @Override
    public void run() {
        String diaChiKhach = socket.getRemoteSocketAddress().toString();
        System.out.println("[Máy chủ] Máy khách #" + maPhienKhach + " đã kết nối từ " + diaChiKhach);

        // KỸ THUẬT BẮT BUỘC CHƯƠNG 5 & 6: Mở Socket, BufferedReader, PrintWriter trong try-with-resources
        // để tự động giải phóng tài nguyên ngay khi máy khách ngắt kết nối hoặc xảy ra lỗi mạng.
        try (Socket s = this.socket;
             BufferedReader in = new BufferedReader(
                     new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter out = new PrintWriter(
                     new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8), true)) {

            // Gửi lời chào đầu phiên
            out.println("OK|Chào mừng Máy khách #" + maPhienKhach
                    + " đến với Máy chủ Thời khoá biểu DAU (Đề 06). Gõ HELP để xem bảng lệnh.");
            out.println(DAU_KET_THUC);

            String dongLenh;
            while ((dongLenh = in.readLine()) != null) {
                dongLenh = dongLenh.trim();
                if (dongLenh.isEmpty()) {
                    out.println("WARN|Lệnh rỗng. Gõ HELP để xem hướng dẫn.");
                    out.println(DAU_KET_THUC);
                    continue;
                }

                if (dongLenh.equalsIgnoreCase("QUIT") || dongLenh.equalsIgnoreCase("EXIT")) {
                    out.println("BYE|Tạm biệt Máy khách #" + maPhienKhach + "! Đóng kết nối an toàn.");
                    out.println(DAU_KET_THUC);
                    break;
                }

                xuLyLenh(dongLenh, out);
                out.println(DAU_KET_THUC);
            }
        } catch (IOException e) {
            System.err.println("[Máy chủ] Kết nối Máy khách #" + maPhienKhach + " đóng: " + e.getMessage());
        } finally {
            System.out.println("[Máy chủ] Máy khách #" + maPhienKhach + " đã ngắt kết nối.");
        }
    }

    private void xuLyLenh(String dongLenh, PrintWriter out) {
        String[] phan = dongLenh.split("\\|");
        String tenLenh = phan[0].trim().toUpperCase();

        try {
            switch (tenLenh) {
                case "THEM" -> xuLyLenhThem(phan, out);
                case "XEM" -> xuLyLenhXem(phan, out);
                case "PHONGTRONG" -> xuLyLenhPhongTrong(phan, out);
                case "THONGKE" -> xuLyLenhThongKe(out);
                case "HELP" -> inHuongDan(out);
                default -> out.println("ERR|CU_PHAP|Lệnh không tồn tại: '" + tenLenh
                        + "'. Các lệnh hợp lệ: THEM, XEM, PHONGTRONG, THONGKE, HELP, QUIT.");
            }
        } catch (IllegalArgumentException e) {
            out.println("ERR|DU_LIEU_KHONG_HOP_LE|" + e.getMessage());
        } catch (Exception e) {
            out.println("ERR|LOI_HE_THONG|" + e.getMessage());
        }
    }

    /**
     * Xử lý lệnh THEM|MaKhoa|MaLop|TenMon|MaPhong|GiangVien|Thu|TietBD|TietKT
     */
    private void xuLyLenhThem(String[] phan, PrintWriter out) {
        if (phan.length < 9) {
            out.println("ERR|CU_PHAP|Cú pháp đúng: THEM|MaKhoa|MaLop|TenMon|MaPhong|GiangVien|Thu|TietBD|TietKT");
            out.println("  Ví dụ: THEM|CNTT|AJP201_02|Lập trình Java nâng cao|A201|TS. Đỗ Phúc Hảo|2|7|9");
            return;
        }
        String maKhoa = phan[1].trim();
        String maLop = phan[2].trim();
        String tenMon = phan[3].trim();
        String maPhong = phan[4].trim();
        String giangVien = phan[5].trim();
        ThuTrongTuan thu = ThuTrongTuan.tuChuoi(phan[6].trim());
        int tietBD = Integer.parseInt(phan[7].trim());
        int tietKT = Integer.parseInt(phan[8].trim());

        KhungGio khungGio = new KhungGio(thu, tietBD, tietKT);

        try {
            Lich lichMoi = quanLy.themLich(maKhoa, maLop, tenMon, maPhong, giangVien, khungGio);
            out.println("OK|THEM_THANH_CONG|Đã xếp lịch thành công:");
            out.println("  -> " + lichMoi.dinhDangDong());
        } catch (TrungLichException ex) {
            // Bắt ngoại lệ tự định nghĩa TrungLichException và hiển thị kèm gợi ý khung giờ thay thế gần nhất
            String goiYText = ex.getKhungGioGoiY()
                    .map(kg -> "GỢI Ý KHUNG GIỜ THAY THẾ GẦN NHẤT tại phòng " + maPhong.toUpperCase() + ": " + kg)
                    .orElse("Không còn khung giờ trống phù hợp tại phòng này trong tuần");
            out.println("CONFLICT|" + ex.getLoaiTrung() + "|PHÁT HIỆN TRÙNG LỊCH: " + ex.getMessage());
            out.println("  -> Lịch đang chiếm chỗ: " + ex.getLichBiTrung().dinhDangDong());
            out.println("  -> [MỞ RỘNG] " + goiYText);
        }
    }

    /**
     * Xử lý lệnh XEM|PHONG|<MaPhong>, XEM|LOP|<MaLop>, XEM|GV|<TenGV>, hoặc XEM|ALL
     */
    private void xuLyLenhXem(String[] phan, PrintWriter out) {
        String cheDo = (phan.length >= 2) ? phan[1].trim().toUpperCase() : "ALL";

        switch (cheDo) {
            case "PHONG" -> {
                if (phan.length < 3 || phan[2].isBlank()) {
                    out.println("ERR|CU_PHAP|Thiếu mã phòng. Cú pháp: XEM|PHONG|<MaPhong> (ví dụ: XEM|PHONG|A201)");
                    return;
                }
                String maPhong = phan[2].trim().toUpperCase();
                List<Lich> ds = quanLy.xemTheoPhong(maPhong);
                out.println("OK|XEM_PHONG|Thời khoá biểu Phòng " + maPhong + " (" + ds.size() + " buổi):");
                inDanhSachLich(ds, out);
            }
            case "LOP" -> {
                if (phan.length < 3 || phan[2].isBlank()) {
                    out.println("ERR|CU_PHAP|Thiếu mã lớp. Cú pháp: XEM|LOP|<MaLop> (ví dụ: XEM|LOP|AJP201_01)");
                    return;
                }
                String maLop = phan[2].trim().toUpperCase();
                List<Lich> ds = quanLy.xemTheoLop(maLop);
                out.println("OK|XEM_LOP|Thời khoá biểu Lớp học phần '" + maLop + "' (" + ds.size() + " buổi):");
                inDanhSachLich(ds, out);
            }
            case "GV" -> {
                if (phan.length < 3 || phan[2].isBlank()) {
                    out.println("ERR|CU_PHAP|Thiếu tên giảng viên. Cú pháp: XEM|GV|<TenGiangVien>");
                    return;
                }
                String tenGV = phan[2].trim();
                List<Lich> ds = quanLy.xemTheoGiangVien(tenGV);
                out.println("OK|XEM_GV|Thời khoá biểu Giảng viên '" + tenGV + "' (" + ds.size() + " buổi):");
                inDanhSachLich(ds, out);
            }
            case "ALL" -> {
                List<Lich> ds = quanLy.xemToanBo();
                out.println("OK|XEM_ALL|Toàn bộ Thời khoá biểu toàn trường (" + ds.size() + " buổi):");
                inDanhSachLich(ds, out);
            }
            default -> out.println("ERR|CU_PHAP|Chế độ XEM không hợp lệ. Hãy dùng: XEM|PHONG|<Mã>, XEM|LOP|<Mã>, XEM|GV|<Tên>, hoặc XEM|ALL");
        }
    }

    private void inDanhSachLich(List<Lich> ds, PrintWriter out) {
        if (ds.isEmpty()) {
            out.println("  (Không có lịch học nào khớp yêu cầu)");
        } else {
            for (int i = 0; i < ds.size(); i++) {
                out.printf("  %2d. %s%n", i + 1, ds.get(i).dinhDangDong());
            }
        }
    }

    /**
     * Xử lý lệnh PHONGTRONG|Thu|TietBD|TietKT
     */
    private void xuLyLenhPhongTrong(String[] phan, PrintWriter out) {
        if (phan.length < 4) {
            out.println("ERR|CU_PHAP|Cú pháp đúng: PHONGTRONG|Thu|TietBD|TietKT (ví dụ: PHONGTRONG|2|1|3)");
            return;
        }
        ThuTrongTuan thu = ThuTrongTuan.tuChuoi(phan[1].trim());
        int tietBD = Integer.parseInt(phan[2].trim());
        int tietKT = Integer.parseInt(phan[3].trim());
        KhungGio canTim = new KhungGio(thu, tietBD, tietKT);

        List<Phong> dsTrong = quanLy.timPhongTrong(canTim);
        out.println("OK|PHONG_TRONG|Danh sách phòng trống vào " + canTim + " (" + dsTrong.size() + " phòng):");
        if (dsTrong.isEmpty()) {
            out.println("  (Tất cả các phòng đều đã kín trong khung giờ này)");
        } else {
            for (Phong p : dsTrong) {
                out.println("  + " + p);
            }
        }
    }

    private void xuLyLenhThongKe(PrintWriter out) {
        out.println("OK|THONG_KE|Báo cáo thống kê từ Streams:");
        for (String dong : quanLy.thongKeStreams()) {
            out.println("  " + dong);
        }
    }

    private void inHuongDan(PrintWriter out) {
        // Dùng Text Block (Chương 6 - Trang 11) cho chuỗi nhiều dòng gọn gàng, dễ đọc
        String bangLenh = """
                OK|HELP|=== BẢNG LỆNH GIAO THỨC MÁY CHỦ THỜI KHOÁ BIỂU (ĐỀ 06) ===
                  1. THEM|MaKhoa|MaLop|TenMon|MaPhong|GiangVien|Thu|TietBD|TietKT
                     -> Thêm lịch học mới, tự động phát hiện trùng và gợi ý khung giờ thay thế.
                  2. XEM|PHONG|<MaPhong>
                     -> In thời khoá biểu theo phòng (VD: XEM|PHONG|A201).
                  3. XEM|LOP|<MaLop>
                     -> In thời khoá biểu theo lớp học phần (VD: XEM|LOP|AJP201_01).
                  4. XEM|GV|<TenGiangVien>
                     -> In thời khoá biểu theo giảng viên (VD: XEM|GV|Đỗ Phúc Hảo).
                  5. XEM|ALL
                     -> In toàn bộ thời khoá biểu toàn trường.
                  6. PHONGTRONG|Thu|TietBD|TietKT
                     -> Tìm danh sách phòng trống theo khung giờ (VD: PHONGTRONG|2|1|3).
                  7. THONGKE
                     -> Xem thống kê công suất phòng, số buổi theo khoa & giảng viên bằng Streams.
                  8. QUIT
                     -> Ngắt kết nối máy khách.""";
        out.println(bangLenh);
    }
}
