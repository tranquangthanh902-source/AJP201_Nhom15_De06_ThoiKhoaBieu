package vn.dau.cntt.tkb.service;

import vn.dau.cntt.tkb.exception.TrungLichException;
import vn.dau.cntt.tkb.model.KhungGio;
import vn.dau.cntt.tkb.model.Lich;
import vn.dau.cntt.tkb.model.Phong;
import vn.dau.cntt.tkb.model.ThuTrongTuan;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * Lớp dịch vụ trung tâm QuanLyThoiKhoaBieu.
 * Quản lý trạng thái dùng chung của toàn bộ máy chủ TCP:
 * - Cấu trúc dữ liệu bắt buộc: Map<Phong, List<Lich>> lưu danh sách lịch học theo từng phòng.
 * - Đồng bộ hoá bắt buộc: synchronized theo đối tượng Phong chuẩn hoá (canonical room lock)
 *   kết hợp kiểm tra chéo giảng viên/lớp học phần an toàn luồng.
 * - Luồng nền định kỳ: dùng ScheduledExecutorService xuất thời khoá biểu ra tệp CSV và TXT định kỳ.
 * - Phần Mở rộng Đề 06: Gợi ý khung giờ thay thế gần nhất khi phát hiện trùng lịch.
 */
public class QuanLyThoiKhoaBieu {

    /**
     * KỸ THUẬT BẮT BUỘC ĐỀ 06: Map<Phong, List<Lich>> lưu trữ danh sách lịch của từng phòng học.
     * Dùng ConcurrentHashMap để nhiều luồng có thể truy cập danh mục phòng đồng thời mà không làm hỏng bảng băm.
     */
    private final Map<Phong, List<Lich>> lichTheoPhong = new ConcurrentHashMap<>();

    /**
     * Bảng ánh xạ mã phòng -> đối tượng Phong duy nhất (canonical instance).
     * MỤC ĐÍCH QUAN TRỌNG:
     * Khi hai máy khách gửi hai chuỗi "A201" và tạo hai đối tượng `new Phong("A201")` khác địa chỉ ô nhớ,
     * nếu ta viết `synchronized (phongMoi)` thì hai luồng sẽ khóa trên hai đối tượng khác nhau!
     * Bằng cách lấy đối tượng Phong chuẩn hoá từ `danhMucPhong`, mọi luồng thao tác trên phòng "A201"
     * đều khóa trên ĐÚNG CÙNG MỘT tham chiếu đối tượng `Phong` duy nhất (`synchronized (phongChuan)`).
     */
    private final ConcurrentHashMap<String, Phong> danhMucPhong = new ConcurrentHashMap<>();

    /**
     * Khóa phụ trợ dùng khi kiểm tra trùng giảng viên hoặc trùng lớp học phần giữa hai phòng khác nhau.
     * Để tránh deadlock (Chương 4 - Trang 21), ta chỉ giữ khóa kiểm tra chéo trong tích tắc khi đối chiếu.
     */
    private final Object khoaKiemTraCheo = new Object();

    /**
     * Bộ đếm số lượt thêm lịch thành công và số lượt bị từ chối do trùng lịch (phục vụ thống kê).
     */
    private final AtomicInteger soLichThemThanhCong = new AtomicInteger(0);
    private final AtomicInteger soLanPhatHienTrung = new AtomicInteger(0);

    /**
     * Luồng nền xuất thời khoá biểu định kỳ (Yêu cầu phần Đồng thời Đề 06).
     */
    private final ScheduledExecutorService boLapLichXuatTep = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "LuongNen-XuatTKB");
        t.setDaemon(true);
        return t;
    });

    private final Path tepCsv;
    private final Path tepBaoCaoTxt;

    public QuanLyThoiKhoaBieu(Path thuMucDuLieu) {
        this.tepCsv = thuMucDuLieu.resolve("thoi_khoa_bieu.csv");
        this.tepBaoCaoTxt = thuMucDuLieu.resolve("thoi_khoa_bieu_xuat.txt");
        khoiTaoDanhMucPhongMacDinh();
    }

    /**
     * Khởi tạo sẵn các phòng học tiêu chuẩn của trường để lệnh PHONGTRONG luôn có danh sách phòng thực tế.
     */
    private void khoiTaoDanhMucPhongMacDinh() {
        List<Phong> macDinh = List.of(
                new Phong("A101", "Tòa A", 80),
                new Phong("A102", "Tòa A", 60),
                new Phong("A201", "Tòa A", 60),
                new Phong("A202", "Tòa A", 50),
                new Phong("B101", "Tòa B", 100),
                new Phong("B203", "Tòa B", 60),
                new Phong("C301", "Tòa C - Phòng Máy", 45),
                new Phong("C302", "Tòa C - Phòng Máy", 45)
        );
        for (Phong p : macDinh) {
            layHoacDangKyPhong(p.getMaPhong(), p.getToaNha(), p.getSucChua());
        }
    }

    /**
     * Trả về đối tượng Phong chuẩn hoá duy nhất cho mỗi mã phòng.
     */
    public Phong layHoacDangKyPhong(String maPhong, String toaNha, int sucChua) {
        String maChuan = maPhong.trim().toUpperCase();
        Phong phongChuan = danhMucPhong.computeIfAbsent(maChuan, k -> new Phong(k, toaNha, sucChua));
        lichTheoPhong.computeIfAbsent(phongChuan, k -> Collections.synchronizedList(new ArrayList<>()));
        return phongChuan;
    }

    public Phong layHoacDangKyPhong(String maPhong) {
        return layHoacDangKyPhong(maPhong, null, 60);
    }

    /**
     * KỸ THUẬT BẮT BUỘC ĐỀ 06:
     * - synchronized theo phòng: đảm bảo khi 2 khoa cùng gửi lịch vào cùng 1 phòng tại cùng một thời điểm,
     *   chỉ 1 khoa thêm được và khoa còn lại bị phát hiện trùng chính xác.
     * - anyMatch (Streams API - Chương 2): dùng để phát hiện trùng phòng, trùng giảng viên, hoặc trùng lớp học phần.
     * - MỞ RỘNG ĐỀ 06: Tự động tìm và gợi ý khung giờ thay thế gần nhất khi bị trùng.
     */
    public Lich themLich(String maKhoa, String maLopHocPhan, String tenMonHoc,
                         String maPhong, String giangVien, KhungGio khungGio) throws TrungLichException {

        // 1. Lấy đối tượng Phong chuẩn hoá duy nhất làm khoá đồng bộ (Canonical Lock per Room)
        Phong phongChuan = layHoacDangKyPhong(maPhong);

        // 2. ĐỒNG BỘ HOÁ THEO PHÒNG (Kỹ thuật bắt buộc Đề 06)
        synchronized (phongChuan) {
            List<Lich> danhSachCuaPhong = lichTheoPhong.get(phongChuan);

            // 2a. Kiểm tra trùng phòng bằng Stream.anyMatch (Kỹ thuật bắt buộc Đề 06)
            boolean biTrungPhong = danhSachCuaPhong.stream()
                    .anyMatch(lichCu -> lichCu.khungGio().giaoNhau(khungGio));

            if (biTrungPhong) {
                soLanPhatHienTrung.incrementAndGet();
                Lich lichGayTrung = danhSachCuaPhong.stream()
                        .filter(lichCu -> lichCu.khungGio().giaoNhau(khungGio))
                        .findFirst()
                        .orElseThrow();
                KhungGio goiY = goiYKhungGioThayTheGanNhat(phongChuan, giangVien, maLopHocPhan, khungGio)
                        .orElse(null);
                throw new TrungLichException(
                        "TRUNG_PHONG",
                        String.format("Phòng %s đã có lớp %s (%s - GV %s) học vào %s",
                                phongChuan.getMaPhong(), lichGayTrung.maLopHocPhan(),
                                lichGayTrung.tenMonHoc(), lichGayTrung.giangVien(), lichGayTrung.khungGio()),
                        lichGayTrung,
                        goiY
                );
            }

            // 2b. Kiểm tra trùng giảng viên hoặc trùng lớp học phần trên toàn bộ các phòng
            synchronized (khoaKiemTraCheo) {
                boolean biTrungGiangVien = lichTheoPhong.values().stream()
                        .flatMap(List::stream)
                        .anyMatch(lichCu -> lichCu.giangVien().equalsIgnoreCase(giangVien.trim())
                                && lichCu.khungGio().giaoNhau(khungGio));

                if (biTrungGiangVien) {
                    soLanPhatHienTrung.incrementAndGet();
                    Lich lichGayTrung = lichTheoPhong.values().stream()
                            .flatMap(List::stream)
                            .filter(lichCu -> lichCu.giangVien().equalsIgnoreCase(giangVien.trim())
                                    && lichCu.khungGio().giaoNhau(khungGio))
                            .findFirst()
                            .orElseThrow();
                    KhungGio goiY = goiYKhungGioThayTheGanNhat(phongChuan, giangVien, maLopHocPhan, khungGio)
                            .orElse(null);
                    throw new TrungLichException(
                            "TRUNG_GIANG_VIEN",
                            String.format("Giảng viên %s đang dạy lớp %s tại phòng %s vào %s",
                                    giangVien, lichGayTrung.maLopHocPhan(),
                                    lichGayTrung.phong().getMaPhong(), lichGayTrung.khungGio()),
                            lichGayTrung,
                            goiY
                    );
                }

                boolean biTrungLop = lichTheoPhong.values().stream()
                        .flatMap(List::stream)
                        .anyMatch(lichCu -> lichCu.maLopHocPhan().equalsIgnoreCase(maLopHocPhan.trim())
                                && lichCu.khungGio().giaoNhau(khungGio));

                if (biTrungLop) {
                    soLanPhatHienTrung.incrementAndGet();
                    Lich lichGayTrung = lichTheoPhong.values().stream()
                            .flatMap(List::stream)
                            .filter(lichCu -> lichCu.maLopHocPhan().equalsIgnoreCase(maLopHocPhan.trim())
                                    && lichCu.khungGio().giaoNhau(khungGio))
                            .findFirst()
                            .orElseThrow();
                    KhungGio goiY = goiYKhungGioThayTheGanNhat(phongChuan, giangVien, maLopHocPhan, khungGio)
                            .orElse(null);
                    throw new TrungLichException(
                            "TRUNG_LOP_HOC_PHAN",
                            String.format("Lớp học phần %s đã có lịch học tại phòng %s vào %s",
                                    maLopHocPhan, lichGayTrung.phong().getMaPhong(), lichGayTrung.khungGio()),
                            lichGayTrung,
                            goiY
                    );
                }

                // 3. Không có bất kỳ xung đột nào -> Tạo bản ghi Lich bất biến và lưu vào Map
                Lich lichMoi = new Lich(maKhoa, maLopHocPhan, tenMonHoc, phongChuan, giangVien, khungGio);
                danhSachCuaPhong.add(lichMoi);
                soLichThemThanhCong.incrementAndGet();
                return lichMoi;
            }
        }
    }

    /**
     * MỤC MỞ RỘNG ĐỀ 06: Gợi ý khung giờ thay thế gần nhất khi bị trùng.
     *
     * Thuật toán tìm kiếm:
     * - Giữ nguyên thời lượng (số tiết) của buổi học yêu cầu.
     * - Quét ưu tiên trong cùng ngày (thứ) trước, chọn khung giờ có khoảng cách tiết bắt đầu gần nhất
     *   mà cả Phòng học, Giảng viên và Lớp học phần đều rảnh (kiểm bằng anyMatch).
     * - Nếu ngày hôm đó đã kín, tiếp tục quét sang các ngày lân cận trong tuần.
     */
    public Optional<KhungGio> goiYKhungGioThayTheGanNhat(
            Phong phong, String giangVien, String maLop, KhungGio khungGioYeuCau) {

        int soTietCan = khungGioYeuCau.soTiet();
        ThuTrongTuan[] danhSachThu = ThuTrongTuan.values();

        // Sắp xếp các thứ trong tuần theo độ gần với thứ yêu cầu
        List<ThuTrongTuan> thuTheoDoGan = java.util.Arrays.stream(danhSachThu)
                .sorted(Comparator.comparingInt(
                        t -> Math.abs(t.getSoThu() - khungGioYeuCau.thu().getSoThu())))
                .toList();

        List<Lich> toanBoLich = layTatCaLichSnapshot();
        List<Lich> lichCuaPhong = toanBoLich.stream()
                .filter(l -> l.phong().equals(phong))
                .toList();

        for (ThuTrongTuan thuUngVien : thuTheoDoGan) {
            KhungGio totNhatTrongNgay = null;
            int khoangCachTietNhoNhat = Integer.MAX_VALUE;

            for (int tietBD = KhungGio.TIET_TOI_THIEU;
                 tietBD <= KhungGio.TIET_TOI_DA - soTietCan + 1;
                 tietBD++) {
                int tietKT = tietBD + soTietCan - 1;

                // Tránh buổi học vắt ngang qua giờ nghỉ trưa (tiết 5 là hết ca sáng, tiết 6 bắt đầu ca chiều)
                if (tietBD <= 5 && tietKT >= 6 && soTietCan <= 5) {
                    continue;
                }

                KhungGio ungVien = new KhungGio(thuUngVien, tietBD, tietKT);

                boolean trungPhong = lichCuaPhong.stream()
                        .anyMatch(l -> l.khungGio().giaoNhau(ungVien));
                if (trungPhong) continue;

                boolean trungGVHoacLop = toanBoLich.stream()
                        .anyMatch(l -> (l.giangVien().equalsIgnoreCase(giangVien.trim())
                                || l.maLopHocPhan().equalsIgnoreCase(maLop.trim()))
                                && l.khungGio().giaoNhau(ungVien));
                if (trungGVHoacLop) continue;

                int khoangCach = Math.abs(tietBD - khungGioYeuCau.tietBatDau());
                if (khoangCach < khoangCachTietNhoNhat) {
                    khoangCachTietNhoNhat = khoangCach;
                    totNhatTrongNgay = ungVien;
                }
            }

            if (totNhatTrongNgay != null) {
                return Optional.of(totNhatTrongNgay);
            }
        }
        return Optional.empty();
    }

    /**
     * Xem thời khoá biểu theo một phòng cụ thể, sắp xếp bằng Comparator nhiều tiêu chí.
     */
    public List<Lich> xemTheoPhong(String maPhong) {
        Phong khoa = new Phong(maPhong);
        List<Lich> ds = lichTheoPhong.get(khoa);
        if (ds == null) {
            return List.of();
        }
        synchronized (ds) {
            return ds.stream()
                    .sorted(Lich.SO_SANH_THEO_KHUNG_GIO_VA_LOP)
                    .toList();
        }
    }

    /**
     * Xem thời khoá biểu theo mã lớp học phần (hoặc tiền tố lớp), sắp xếp bằng Comparator nhiều tiêu chí.
     */
    public List<Lich> xemTheoLop(String maLop) {
        String tuKhoa = maLop.trim().toUpperCase();
        return layTatCaLichSnapshot().stream()
                .filter(l -> l.maLopHocPhan().equalsIgnoreCase(tuKhoa)
                        || l.maLopHocPhan().startsWith(tuKhoa))
                .sorted(Lich.SO_SANH_THEO_LOP_VA_GIO)
                .toList();
    }

    /**
     * Xem thời khoá biểu theo giảng viên.
     */
    public List<Lich> xemTheoGiangVien(String tenGiangVien) {
        String tuKhoa = tenGiangVien.trim().toLowerCase();
        return layTatCaLichSnapshot().stream()
                .filter(l -> l.giangVien().toLowerCase().contains(tuKhoa))
                .sorted(Lich.SO_SANH_TOAN_TRUONG)
                .toList();
    }

    /**
     * Xem toàn bộ thời khoá biểu toàn trường, sắp xếp theo Thứ -> Tiết -> Phòng -> Lớp.
     */
    public List<Lich> xemToanBo() {
        return layTatCaLichSnapshot().stream()
                .sorted(Lich.SO_SANH_TOAN_TRUONG)
                .toList();
    }

    /**
     * YÊU CẦU ĐỀ 06: Tìm danh sách phòng trống trong một khung giờ cho trước.
     * Sử dụng Streams + anyMatch để lọc ra những phòng KHÔNG có lịch nào giao nhau với `khungGioCanTim`.
     */
    public List<Phong> timPhongTrong(KhungGio khungGioCanTim) {
        return lichTheoPhong.entrySet().stream()
                .filter(entry -> {
                    List<Lich> lichCuaPhong = entry.getValue();
                    synchronized (lichCuaPhong) {
                        // Phòng trống là phòng KHÔNG có lịch nào giao nhau với khungGioCanTim
                        return lichCuaPhong.stream()
                                .noneMatch(lich -> lich.khungGio().giaoNhau(khungGioCanTim));
                    }
                })
                .map(Map.Entry::getKey)
                .sorted(Comparator.comparing(Phong::getMaPhong))
                .toList();
    }

    /**
     * Thống kê tổng hợp bằng Streams và Collectors (Chương 2, 3, 6):
     * - Tổng số buổi học, tổng số tiết theo từng Phòng
     * - Tổng số tiết giảng dạy theo từng Khoa và Giảng viên
     * - Khung giờ/Thứ cao điểm nhất
     */
    public List<String> thongKeStreams() {
        List<Lich> tatCa = layTatCaLichSnapshot();
        List<String> dong = new ArrayList<>();
        dong.add("=== THỐNG KÊ THỜI KHOÁ BIỂU (STREAMS & COLLECTORS) ===");
        dong.add(String.format("Tổng số phòng quản lý: %d | Tổng số buổi học: %d | Thêm thành công: %d | Phát hiện trùng: %d",
                lichTheoPhong.size(), tatCa.size(), soLichThemThanhCong.get(), soLanPhatHienTrung.get()));

        // 1. Thống kê số tiết sử dụng của từng phòng (groupingBy + summingInt)
        Map<String, Integer> soTietTheoPhong = tatCa.stream()
                .collect(Collectors.groupingBy(
                        l -> l.phong().getMaPhong(),
                        TreeMap::new,
                        Collectors.summingInt(l -> l.khungGio().soTiet())
                ));
        dong.add("-- Công suất sử dụng phòng (tổng số tiết/tuần) --");
        for (Phong p : danhMucPhong.values().stream().sorted().toList()) {
            int tiet = soTietTheoPhong.getOrDefault(p.getMaPhong(), 0);
            double tyLe = (tiet * 100.0) / (7 * 12); // 7 ngày * 12 tiết
            dong.add(String.format("  + Phòng %-5s (%-18s): %2d tiết/tuần (hiệu suất %.1f%%)",
                    p.getMaPhong(), p.getToaNha(), tiet, tyLe));
        }

        // 2. Thống kê số lớp theo Khoa gửi lịch
        Map<String, Long> soBuoiTheoKhoa = tatCa.stream()
                .collect(Collectors.groupingBy(Lich::maKhoa, TreeMap::new, Collectors.counting()));
        dong.add("-- Số buổi học theo Khoa --");
        soBuoiTheoKhoa.forEach((khoa, soBuoi) ->
                dong.add(String.format("  + Khoa %-10s: %d buổi học", khoa, soBuoi)));

        // 3. Thống kê số tiết dạy theo Giảng viên (sắp giảm dần theo số tiết)
        Map<String, Integer> soTietTheoGV = tatCa.stream()
                .collect(Collectors.groupingBy(
                        Lich::giangVien,
                        Collectors.summingInt(l -> l.khungGio().soTiet())
                ));
        dong.add("-- Khối lượng giảng dạy theo Giảng viên --");
        soTietTheoGV.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed()
                        .thenComparing(Map.Entry::getKey))
                .forEach(e -> dong.add(String.format("  + GV %-20s: %2d tiết/tuần", e.getKey(), e.getValue())));

        return dong;
    }

    /**
     * Lấy bản sao an toàn luồng (snapshot) của toàn bộ danh sách lịch hiện có.
     */
    public List<Lich> layTatCaLichSnapshot() {
        List<Lich> ketQua = new ArrayList<>();
        for (List<Lich> ds : lichTheoPhong.values()) {
            synchronized (ds) {
                ketQua.addAll(ds);
            }
        }
        return ketQua;
    }

    /**
     * Bắt đầu luồng nền định kỳ xuất thời khoá biểu ra tệp CSV và TXT (Yêu cầu phần Đồng thời Đề 06).
     */
    public void batDauLuongNenXuatDinhKy(long chuKyGiay) {
        boLapLichXuatTep.scheduleAtFixedRate(() -> {
            try {
                xuatThoiKhoaBieuRaTep();
            } catch (Exception e) {
                System.err.println("[Luồng nền] Lỗi xuất thời khoá biểu định kỳ: " + e.getMessage());
            }
        }, chuKyGiay, chuKyGiay, TimeUnit.SECONDS);
    }

    public void dungLuongNen() {
        boLapLichXuatTep.shutdown();
        try {
            xuatThoiKhoaBieuRaTep();
        } catch (IOException e) {
            System.err.println("[Hệ thống] Lỗi lưu tệp lần cuối: " + e.getMessage());
        }
    }

    /**
     * Xuất toàn bộ thời khoá biểu ra tệp CSV và tệp báo cáo văn bản định dạng bảng.
     * Sử dụng try-with-resources (Kỹ thuật bắt buộc Chương 6 - Trang 18) để tự động đóng tệp an toàn.
     */
    public synchronized void xuatThoiKhoaBieuRaTep() throws IOException {
        if (tepCsv.getParent() != null) {
            Files.createDirectories(tepCsv.getParent());
        }
        List<Lich> tatCa = xemToanBo();

        // 1. Ghi tệp CSV bằng try-with-resources
        try (BufferedWriter writer = Files.newBufferedWriter(tepCsv, StandardCharsets.UTF_8)) {
            writer.write("MaKhoa,MaLopHocPhan,TenMonHoc,MaPhong,GiangVien,Thu,TietBatDau,TietKetThuc,ThoiDiemTao");
            writer.newLine();
            for (Lich l : tatCa) {
                writer.write(l.toCsvRow());
                writer.newLine();
            }
        }

        // 2. Ghi tệp báo cáo Thời khoá biểu tổng hợp theo Phòng và theo Lớp bằng try-with-resources
        try (BufferedWriter writer = Files.newBufferedWriter(tepBaoCaoTxt, StandardCharsets.UTF_8)) {
            String thoiGian = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
            writer.write("========================================================================================\n");
            writer.write("           BẢNG THỜI KHOÁ BIỂU TOÀN TRƯỜNG (XUẤT ĐỊNH KỲ LÚC " + thoiGian + ")\n");
            writer.write("========================================================================================\n\n");

            writer.write("I. THỜI KHOÁ BIỂU THEO PHÒNG HỌC:\n");
            for (Phong p : danhMucPhong.values().stream().sorted().toList()) {
                List<Lich> dsPhong = xemTheoPhong(p.getMaPhong());
                writer.write("----------------------------------------------------------------------------------------\n");
                writer.write("Phòng: " + p + " - Số buổi học: " + dsPhong.size() + "\n");
                if (dsPhong.isEmpty()) {
                    writer.write("  (Chưa có lịch đăng ký)\n");
                } else {
                    for (Lich l : dsPhong) {
                        writer.write("  " + l.dinhDangDong() + "\n");
                    }
                }
            }

            writer.write("\nII. THỜI KHOÁ BIỂU THEO LỚP HỌC PHẦN:\n");
            Map<String, List<Lich>> theoLop = tatCa.stream()
                    .collect(Collectors.groupingBy(Lich::maLopHocPhan, TreeMap::new, Collectors.toList()));
            for (var entry : theoLop.entrySet()) {
                writer.write("----------------------------------------------------------------------------------------\n");
                writer.write("Lớp học phần: " + entry.getKey() + "\n");
                entry.getValue().stream()
                        .sorted(Lich.SO_SANH_THEO_LOP_VA_GIO)
                        .forEach(l -> {
                            try {
                                writer.write("  " + l.dinhDangDong() + "\n");
                            } catch (IOException ignored) {
                            }
                        });
            }

            writer.write("\nIII. THỐNG KÊ HỆ THỐNG:\n");
            for (String dongTK : thongKeStreams()) {
                writer.write(dongTK + "\n");
            }
        }
    }

    /**
     * Nạp dữ liệu thời khoá biểu từ tệp CSV nếu tệp đã tồn tại, hoặc nạp dữ liệu mẫu ban đầu.
     */
    public void napDuLieuBanDau() {
        if (Files.exists(tepCsv)) {
            int dem = 0;
            // Dùng try-with-resources khi đọc tệp CSV (Chương 6)
            try (BufferedReader reader = Files.newBufferedReader(tepCsv, StandardCharsets.UTF_8)) {
                String line;
                boolean dongDau = true;
                while ((line = reader.readLine()) != null) {
                    if (dongDau) {
                        dongDau = false;
                        continue;
                    }
                    if (line.isBlank()) continue;
                    try {
                        Lich l = Lich.fromCsvRow(line);
                        themLich(l.maKhoa(), l.maLopHocPhan(), l.tenMonHoc(),
                                l.phong().getMaPhong(), l.giangVien(), l.khungGio());
                        dem++;
                    } catch (Exception e) {
                        System.err.println("[Khởi động] Bỏ qua dòng CSV lỗi: " + e.getMessage());
                    }
                }
            } catch (IOException e) {
                System.err.println("[Khởi động] Không thể đọc tệp CSV: " + e.getMessage());
            }
            if (dem > 0) {
                System.out.println("[Khởi động] Đã nạp " + dem + " lịch học từ tệp " + tepCsv);
                return;
            }
        }

        // Nếu chưa có tệp CSV thì tạo dữ liệu mẫu thực tế của Trường ĐH Kiến trúc Đà Nẵng (DAU)
        try {
            themLich("CNTT", "AJP201_01", "Lập trình Java nâng cao", "A201", "TS. Đỗ Phúc Hảo",
                    new KhungGio(ThuTrongTuan.THU_2, 1, 3));
            themLich("CNTT", "AJP201_01", "Thực hành Java nâng cao", "C301", "TS. Đỗ Phúc Hảo",
                    new KhungGio(ThuTrongTuan.THU_4, 1, 3));
            themLich("CNTT", "NET102_02", "Mạng máy tính", "A201", "ThS. Nguyễn Văn An",
                    new KhungGio(ThuTrongTuan.THU_2, 4, 5));
            themLich("KIENTRUC", "ARC301_01", "Thiết kế kiến trúc 3", "B101", "TS. Trần Minh Tuấn",
                    new KhungGio(ThuTrongTuan.THU_3, 1, 4));
            themLich("XAYDUNG", "CIV205_01", "Kết cấu bê tông cốt thép", "A101", "ThS. Lê Hoàng Nam",
                    new KhungGio(ThuTrongTuan.THU_5, 6, 9));
            xuatThoiKhoaBieuRaTep();
        } catch (Exception e) {
            System.err.println("[Khởi động] Lỗi tạo dữ liệu mẫu: " + e.getMessage());
        }
    }

    public Path getTepCsv() {
        return tepCsv;
    }

    public Path getTepBaoCaoTxt() {
        return tepBaoCaoTxt;
    }

    public Set<String> layDanhSachMaPhong() {
        return danhMucPhong.keySet();
    }
}
