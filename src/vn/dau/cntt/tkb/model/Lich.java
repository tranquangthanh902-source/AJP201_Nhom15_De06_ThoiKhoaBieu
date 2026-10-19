package vn.dau.cntt.tkb.model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.Objects;

/**
 * Record Lich (Chương 6 - Dữ liệu bất biến cho một buổi học phần trong Thời khoá biểu).
 * Lưu thông tin: khoa gửi lịch, mã lớp học phần, tên môn học, phòng học, giảng viên, khung giờ và thời điểm đăng ký.
 */
public record Lich(
        String maKhoa,
        String maLopHocPhan,
        String tenMonHoc,
        Phong phong,
        String giangVien,
        KhungGio khungGio,
        LocalDateTime thoiDiemTao
) {
    private static final DateTimeFormatter DINH_DANG_GIO = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * Hàm dựng gọn kiểm tra và chuẩn hoá dữ liệu đầu vào.
     */
    public Lich {
        if (maKhoa == null || maKhoa.isBlank()) throw new IllegalArgumentException("Mã khoa không được trống");
        if (maLopHocPhan == null || maLopHocPhan.isBlank()) throw new IllegalArgumentException("Mã lớp học phần không được trống");
        if (tenMonHoc == null || tenMonHoc.isBlank()) throw new IllegalArgumentException("Tên môn học không được trống");
        if (giangVien == null || giangVien.isBlank()) throw new IllegalArgumentException("Tên giảng viên không được trống");
        Objects.requireNonNull(phong, "Phòng học không được null");
        Objects.requireNonNull(khungGio, "Khung giờ không được null");

        maKhoa = maKhoa.trim().toUpperCase();
        maLopHocPhan = maLopHocPhan.trim().toUpperCase();
        tenMonHoc = tenMonHoc.trim();
        giangVien = giangVien.trim();
        if (thoiDiemTao == null) {
            thoiDiemTao = LocalDateTime.now();
        }
    }

    public Lich(String maKhoa, String maLopHocPhan, String tenMonHoc, Phong phong, String giangVien, KhungGio khungGio) {
        this(maKhoa, maLopHocPhan, tenMonHoc, phong, giangVien, khungGio, LocalDateTime.now());
    }

    /**
     * KỸ THUẬT BẮT BUỘC ĐỀ 06: Comparator nhiều tiêu chí (Chương 2 & Chương 3).
     *
     * 1. Sắp xếp theo Phòng: Thứ trong tuần -> Tiết bắt đầu -> Tiết kết thúc -> Mã lớp học phần.
     * 2. Sắp xếp theo Lớp học phần: Mã lớp -> Thứ trong tuần -> Tiết bắt đầu -> Mã phòng.
     * 3. Sắp xếp tổng hợp toàn trường: Thứ -> Tiết bắt đầu -> Mã phòng -> Mã lớp.
     */
    public static final Comparator<Lich> SO_SANH_THEO_KHUNG_GIO_VA_LOP = Comparator
            .comparing(Lich::khungGio)
            .thenComparing(Lich::maLopHocPhan)
            .thenComparing(l -> l.phong().getMaPhong());

    public static final Comparator<Lich> SO_SANH_THEO_LOP_VA_GIO = Comparator
            .comparing(Lich::maLopHocPhan)
            .thenComparing(Lich::khungGio)
            .thenComparing(l -> l.phong().getMaPhong());

    public static final Comparator<Lich> SO_SANH_TOAN_TRUONG = Comparator
            .comparing(Lich::khungGio)
            .thenComparing(l -> l.phong().getMaPhong())
            .thenComparing(Lich::maLopHocPhan);

    /**
     * Xuất dòng CSV để lưu tệp định kỳ.
     */
    public String toCsvRow() {
        return String.join(",",
                maKhoa,
                maLopHocPhan,
                tenMonHoc.replace(",", " "),
                phong.getMaPhong(),
                giangVien.replace(",", " "),
                khungGio.thu().name(),
                String.valueOf(khungGio.tietBatDau()),
                String.valueOf(khungGio.tietKetThuc()),
                thoiDiemTao.format(DINH_DANG_GIO));
    }

    /**
     * Đọc một dòng CSV và khôi phục lại đối tượng Lich.
     */
    public static Lich fromCsvRow(String csvLine) {
        String[] p = csvLine.split(",");
        if (p.length < 8) {
            throw new IllegalArgumentException("Dòng CSV không đủ cột: " + csvLine);
        }
        String maKhoa = p[0].trim();
        String maLop = p[1].trim();
        String tenMon = p[2].trim();
        Phong phong = new Phong(p[3].trim());
        String gv = p[4].trim();
        ThuTrongTuan thu = ThuTrongTuan.tuChuoi(p[5].trim());
        int tietBD = Integer.parseInt(p[6].trim());
        int tietKT = Integer.parseInt(p[7].trim());
        LocalDateTime thoiDiem = (p.length >= 9 && !p[8].isBlank())
                ? LocalDateTime.parse(p[8].trim(), DINH_DANG_GIO)
                : LocalDateTime.now();
        return new Lich(maKhoa, maLop, tenMon, phong, gv, new KhungGio(thu, tietBD, tietKT), thoiDiem);
    }

    /**
     * Chuỗi hiển thị ngắn gọn trên một dòng khi trả kết quả qua mạng TCP.
     */
    public String dinhDangDong() {
        return String.format("[%s] Phòng %-5s | %-18s | Lớp: %-10s | Môn: %-22s | GV: %-18s | Khoa: %s",
                khungGio, phong.getMaPhong(), khungGio.thu().getTenHienThi(),
                maLopHocPhan, tenMonHoc, giangVien, maKhoa);
    }
}
