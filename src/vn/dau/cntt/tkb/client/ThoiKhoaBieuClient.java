package vn.dau.cntt.tkb.client;

import vn.dau.cntt.tkb.server.ClientHandler;
import vn.dau.cntt.tkb.server.ThoiKhoaBieuServer;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.ArrayList;

/**
 * Lớp ThoiKhoaBieuClient (Chương 5 - Trang 17: Máy khách TCP kết nối tới Máy chủ).
 *
 * Hỗ trợ 2 chế độ:
 * 1. Chế độ tương tác dòng lệnh (Interactive Console):
 *    Người dùng gõ trực tiếp các lệnh THEM, XEM, PHONGTRONG, THONGKE hoặc chọn menu số tiện lợi.
 * 2. Chế độ mô phỏng đồng thời nhiều Khoa (Concurrent Simulation Demo):
 *    Mô phỏng nhiều Khoa (CNTT, Kiến Trúc, Xây Dựng, Kinh Tế) kết nối TCP cùng lúc,
 *    cố tình gửi lịch học vào cùng Phòng A201 tại cùng thời điểm để kiểm chứng `synchronized theo phòng`,
 *    phát hiện trùng lịch và nhận khung giờ gợi ý thay thế.
 */
public class ThoiKhoaBieuClient {

    private final String host;
    private final int port;

    public ThoiKhoaBieuClient(String host, int port) {
        this.host = host;
        this.port = port;
    }

    /**
     * Gửi một lệnh đơn tới máy chủ và đọc toàn bộ các dòng phản hồi cho tới dấu <<END>>.
     */
    public static List<String> guiLenhVaNhanPhanHoi(BufferedReader in, PrintWriter out, String lenh) throws IOException {
        out.println(lenh);
        return docPhanHoiDenKetThuc(in);
    }

    public static List<String> docPhanHoiDenKetThuc(BufferedReader in) throws IOException {
        List<String> ketQua = new ArrayList<>();
        String line;
        while ((line = in.readLine()) != null) {
            if (ClientHandler.DAU_KET_THUC.equals(line)) {
                break;
            }
            ketQua.add(line);
        }
        return ketQua;
    }

    /**
     * Chế độ tương tác bàn phím dành cho sinh viên / giảng viên khi chạy demo trực tiếp.
     */
    public void chayTuongTac() {
        // Dùng try-with-resources để tự động đóng Socket và luồng vào/ra (Chương 6)
        try (Socket socket = new Socket(host, port);
             BufferedReader serverIn = new BufferedReader(
                     new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter serverOut = new PrintWriter(
                     new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
             BufferedReader banPhim = new BufferedReader(
                     new InputStreamReader(System.in, StandardCharsets.UTF_8))) {

            // Đọc lời chào từ máy chủ
            docPhanHoiDenKetThuc(serverIn).forEach(System.out::println);
            inMenuNhanh();

            while (true) {
                System.out.print("\n[TKB-Client (" + host + ":" + port + ")] Nhập lệnh (hoặc số 1..7, 0 để thoát): ");
                String nhap = banPhim.readLine();
                if (nhap == null) break;
                nhap = nhap.trim();
                if (nhap.isEmpty()) continue;

                String lenhGui = chuyenMenuSangLenh(nhap, banPhim);
                if (lenhGui == null) continue;

                List<String> phanHoi = guiLenhVaNhanPhanHoi(serverIn, serverOut, lenhGui);
                phanHoi.forEach(System.out::println);

                if (lenhGui.equalsIgnoreCase("QUIT") || lenhGui.equalsIgnoreCase("EXIT")) {
                    break;
                }
            }
        } catch (IOException e) {
            System.err.println("[Máy khách] Không thể kết nối tới máy chủ " + host + ":" + port + " -> " + e.getMessage());
        }
    }

    private void inMenuNhanh() {
        System.out.println("""
                ----------------------------------------------------------------------
                MENU CHỌN NHANH (hoặc gõ thẳng lệnh giao thức như THEM|..., XEM|...):
                  [1] Thêm lịch học mới (nhập từng bước)
                  [2] Xem Thời khoá biểu theo Phòng (XEM|PHONG|...)
                  [3] Xem Thời khoá biểu theo Lớp học phần (XEM|LOP|...)
                  [4] Xem Thời khoá biểu toàn trường (XEM|ALL)
                  [5] Tìm phòng trống theo khung giờ (PHONGTRONG|...)
                  [6] Xem thống kê công suất phòng & giảng viên (THONGKE)
                  [7] Xem bảng hướng dẫn giao thức (HELP)
                  [0] Thoát (QUIT)
                ----------------------------------------------------------------------""");
    }

    private String chuyenMenuSangLenh(String nhap, BufferedReader banPhim) throws IOException {
        return switch (nhap) {
            case "1" -> {
                System.out.print("  - Mã khoa (VD: CNTT): ");
                String khoa = banPhim.readLine().trim();
                System.out.print("  - Mã lớp học phần (VD: AJP201_02): ");
                String lop = banPhim.readLine().trim();
                System.out.print("  - Tên môn học (VD: Lập trình Java nâng cao): ");
                String mon = banPhim.readLine().trim();
                System.out.print("  - Mã phòng (VD: A201): ");
                String phong = banPhim.readLine().trim();
                System.out.print("  - Tên giảng viên (VD: TS. Đỗ Phúc Hảo): ");
                String gv = banPhim.readLine().trim();
                System.out.print("  - Thứ trong tuần (2..7 hoặc CN): ");
                String thu = banPhim.readLine().trim();
                System.out.print("  - Tiết bắt đầu (1..12): ");
                String tietBD = banPhim.readLine().trim();
                System.out.print("  - Tiết kết thúc (1..12): ");
                String tietKT = banPhim.readLine().trim();
                yield String.join("|", "THEM", khoa, lop, mon, phong, gv, thu, tietBD, tietKT);
            }
            case "2" -> {
                System.out.print("  - Nhập mã phòng cần xem (VD: A201): ");
                yield "XEM|PHONG|" + banPhim.readLine().trim();
            }
            case "3" -> {
                System.out.print("  - Nhập mã lớp cần xem (VD: AJP201_01): ");
                yield "XEM|LOP|" + banPhim.readLine().trim();
            }
            case "4" -> "XEM|ALL";
            case "5" -> {
                System.out.print("  - Nhập Thứ (2..7 hoặc CN): ");
                String thu = banPhim.readLine().trim();
                System.out.print("  - Tiết bắt đầu (1..12): ");
                String bd = banPhim.readLine().trim();
                System.out.print("  - Tiết kết thúc (1..12): ");
                String kt = banPhim.readLine().trim();
                yield String.join("|", "PHONGTRONG", thu, bd, kt);
            }
            case "6" -> "THONGKE";
            case "7" -> "HELP";
            case "0" -> "QUIT";
            default -> nhap; // Gửi nguyên văn nếu người dùng gõ trực tiếp lệnh giao thức
        };
    }

    /**
     * KỊCH BẢN THÍ NGHIỆM ĐỒNG THỜI NHIỀU MÁY KHÁCH (Phục vụ Báo cáo Mục 1.4 & Bảo vệ Đề 06).
     *
     * Mô phỏng:
     * - Bắn đồng thời 4 máy khách đại diện cho 4 Khoa (CNTT, KIENTRUC, XAYDUNG, KINHTE) qua TCP.
     * - Dùng CountDownLatch để 3 Khoa cùng gửi lệnh THEM vào CÙNG PHÒNG A201, Thứ 3, Tiết 1-3 tại đúng một mili-giây.
     * - Chứng minh: Nhờ `synchronized theo phòng` và `anyMatch`, chỉ đúng 1 Khoa đăng ký thành công,
     *   2 Khoa còn lại bị phát hiện trùng phòng chính xác và nhận được khung giờ gợi ý thay thế gần nhất!
     * - Sau đó kiểm tra tiếp phát hiện trùng Giảng viên ở 2 phòng khác nhau, truy vấn XEM và PHONGTRONG.
     */
    public void chayKichBanMoPhongDongThoi() throws Exception {
        System.out.println("\n======================================================================");
        System.out.println("  KỊCH BẢN KIỂM THỬ ĐỒNG THỜI NHIỀU KHOA GỬI LỊCH QUA MẠNG TCP (ĐỀ 06)");
        System.out.println("======================================================================\n");

        // Bước 1: Hai khoa (плюс khoa thứ 3) cùng tranh một phòng A201 vào Thứ 3 (Tiết 1-3, Tiết 2-4, Tiết 3-5)
        System.out.println(">>> [THÍ NGHIỆM 1] 3 Khoa cùng gửi lịch đồng thời vào Phòng A201 (Thứ 3, giao nhau tiết 1..5):");
        CountDownLatch vachXuatPhat = new CountDownLatch(1);
        ExecutorService poolKhach = Executors.newFixedThreadPool(3);

        List<String> lenhTranhChap = List.of(
                "THEM|CNTT|AJP201_03|Lập trình Java nâng cao|A201|TS. Đỗ Phúc Hảo|3|1|3",
                "THEM|KIENTRUC|ARC202_01|Lịch sử kiến trúc|A201|ThS. Phạm Quốc Bảo|3|2|4",
                "THEM|XAYDUNG|CIV101_02|Sức bền vật liệu|A201|TS. Hoàng Văn Thái|3|3|5"
        );

        List<Future<String>> ketQuaTranhChap = new ArrayList<>();
        for (int i = 0; i < lenhTranhChap.size(); i++) {
            final int idKhach = i + 1;
            final String lenh = lenhTranhChap.get(i);
            ketQuaTranhChap.add(poolKhach.submit(() -> {
                try (Socket s = new Socket(host, port);
                     BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                     PrintWriter out = new PrintWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8), true)) {
                    docPhanHoiDenKetThuc(in); // Bỏ qua lời chào
                    vachXuatPhat.await();     // Chờ hiệu lệnh xuất phát cùng lúc
                    List<String> ph = guiLenhVaNhanPhanHoi(in, out, lenh);
                    guiLenhVaNhanPhanHoi(in, out, "QUIT");
                    return "  [Máy khách Khoa #" + idKhach + "] Gửi: " + lenh + "\n    -> Kết quả: " + String.join("\n    ", ph);
                }
            }));
        }

        // Phát lệnh cho cả 3 luồng máy khách bắn gói tin TCP cùng một lúc
        vachXuatPhat.countDown();

        for (Future<String> f : ketQuaTranhChap) {
            System.out.println(f.get());
        }
        poolKhach.shutdown();

        // Bước 2: Kiểm tra phát hiện trùng Giảng viên ở phòng khác và thử các lệnh XEM, PHONGTRONG, THONGKE
        try (Socket s = new Socket(host, port);
             BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter out = new PrintWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8), true)) {

            docPhanHoiDenKetThuc(in);

            System.out.println("\n>>> [THÍ NGHIỆM 2] Kiểm tra phát hiện TRÙNG GIẢNG VIÊN (cùng TS. Đỗ Phúc Hảo dạy 2 phòng khác nhau vào Thứ 2 Tiết 2-4):");
            String lenhTrungGV = "THEM|CNTT|AJP201_04|Chuyên đề Java|B203|TS. Đỗ Phúc Hảo|2|2|4";
            System.out.println("  Gửi lệnh: " + lenhTrungGV);
            guiLenhVaNhanPhanHoi(in, out, lenhTrungGV).forEach(l -> System.out.println("    " + l));

            System.out.println("\n>>> [THÍ NGHIỆM 3] Đặt lại theo đúng Khung giờ gợi ý (Thứ 2 Tiết 6-8 tại Phòng B203):");
            String lenhTheoGoiY = "THEM|CNTT|AJP201_04|Chuyên đề Java|B203|TS. Đỗ Phúc Hảo|2|6|8";
            System.out.println("  Gửi lệnh: " + lenhTheoGoiY);
            guiLenhVaNhanPhanHoi(in, out, lenhTheoGoiY).forEach(l -> System.out.println("    " + l));

            System.out.println("\n>>> [THÍ NGHIỆM 4] Truy vấn Thời khoá biểu theo Phòng (XEM|PHONG|A201):");
            guiLenhVaNhanPhanHoi(in, out, "XEM|PHONG|A201").forEach(l -> System.out.println("    " + l));

            System.out.println("\n>>> [THÍ NGHIỆM 5] Truy vấn Thời khoá biểu theo Lớp học phần (XEM|LOP|AJP201):");
            guiLenhVaNhanPhanHoi(in, out, "XEM|LOP|AJP201").forEach(l -> System.out.println("    " + l));

            System.out.println("\n>>> [THÍ NGHIỆM 6] Tìm Phòng trống vào Thứ 2, Tiết 1-3 (PHONGTRONG|2|1|3):");
            guiLenhVaNhanPhanHoi(in, out, "PHONGTRONG|2|1|3").forEach(l -> System.out.println("    " + l));

            System.out.println("\n>>> [THÍ NGHIỆM 7] Thống kê tổng hợp bằng Streams (THONGKE):");
            guiLenhVaNhanPhanHoi(in, out, "THONGKE").forEach(l -> System.out.println("    " + l));

            guiLenhVaNhanPhanHoi(in, out, "QUIT");
        }
    }

    public static void main(String[] args) throws Exception {
        String host = "localhost";
        int port = ThoiKhoaBieuServer.CONG_MAC_DINH;
        boolean chayDemo = false;

        for (String arg : args) {
            if (arg.equalsIgnoreCase("--demo") || arg.equalsIgnoreCase("demo")) {
                chayDemo = true;
            } else if (arg.matches("\\d+")) {
                port = Integer.parseInt(arg);
            } else {
                host = arg;
            }
        }

        ThoiKhoaBieuClient client = new ThoiKhoaBieuClient(host, port);
        if (chayDemo) {
            client.chayKichBanMoPhongDongThoi();
        } else {
            client.chayTuongTac();
        }
    }
}
