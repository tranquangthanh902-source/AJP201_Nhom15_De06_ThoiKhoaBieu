package vn.dau.cntt.tkb.server;

import vn.dau.cntt.tkb.service.QuanLyThoiKhoaBieu;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Lớp ThoiKhoaBieuServer (Chương 5 - Trang 21: Máy chủ TCP đa luồng dùng ServerSocket và ExecutorService).
 *
 * Chức năng chính:
 * - Lắng nghe kết nối TCP từ nhiều khoa / máy khách cùng lúc trên cổng cấu hình (mặc định 5006).
 * - Giao mỗi Socket máy khách cho một luồng trong bể luồng cố định (ExecutorService) xử lý song song.
 * - Khởi chạy luồng nền xuất thời khoá biểu định kỳ ra tệp CSV và TXT.
 */
public class ThoiKhoaBieuServer {
    public static final int CONG_MAC_DINH = 5006;
    private static final int SO_LUONG_TOI_DA = 20;
    private static final long CHU_KY_XUAT_TEP_GIAY = 15L;

    private final int port;
    private final QuanLyThoiKhoaBieu quanLy;
    private final ExecutorService beLuongKhach;
    private final AtomicInteger demKhach = new AtomicInteger(0);
    private volatile boolean dangChay = true;
    private ServerSocket serverSocket;

    public ThoiKhoaBieuServer(int port, Path thuMucDuLieu) {
        this.port = port;
        this.quanLy = new QuanLyThoiKhoaBieu(thuMucDuLieu);
        this.beLuongKhach = Executors.newFixedThreadPool(SO_LUONG_TOI_DA);
    }

    public void khoiChay() {
        // 1. Nạp dữ liệu thời khoá biểu ban đầu và bật luồng nền xuất tệp định kỳ
        quanLy.napDuLieuBanDau();
        quanLy.batDauLuongNenXuatDinhKy(CHU_KY_XUAT_TEP_GIAY);

        // Đăng ký Shutdown Hook để khi bấm Ctrl+C máy chủ vẫn lưu tệp sạch sẽ
        Runtime.getRuntime().addShutdownHook(new Thread(this::dungMayChu, "ShutdownHook-Server"));

        // 2. Mở ServerSocket trong khối try-with-resources (Chương 5 & Chương 6)
        try (ServerSocket server = new ServerSocket(port)) {
            this.serverSocket = server;
            System.out.println("======================================================================");
            System.out.println("  MÁY CHỦ THỜI KHOÁ BIỂU & PHÁT HIỆN TRÙNG LỊCH (ĐỀ 06 - AJP201)");
            System.out.println("  Đang lắng nghe tại cổng TCP: " + port + " (Bể luồng: " + SO_LUONG_TOI_DA + " luồng)");
            System.out.println("  Luồng nền xuất thời khoá biểu định kỳ mỗi " + CHU_KY_XUAT_TEP_GIAY + " giây:");
            System.out.println("    - CSV : " + quanLy.getTepCsv().toAbsolutePath());
            System.out.println("    - TXT : " + quanLy.getTepBaoCaoTxt().toAbsolutePath());
            System.out.println("======================================================================");

            while (dangChay) {
                try {
                    Socket clientSocket = server.accept();
                    int maKhach = demKhach.incrementAndGet();
                    beLuongKhach.submit(new ClientHandler(clientSocket, quanLy, maKhach));
                } catch (IOException e) {
                    if (dangChay) {
                        System.err.println("[Máy chủ] Lỗi khi chấp nhận kết nối: " + e.getMessage());
                    }
                }
            }
        } catch (IOException e) {
            if (dangChay) {
                System.err.println("[Máy chủ] Không thể mở cổng " + port + ": " + e.getMessage());
            }
        } finally {
            dungMayChu();
        }
    }

    public void dungMayChu() {
        if (!dangChay) return;
        dangChay = false;
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException ignored) {
        }
        beLuongKhach.shutdown();
        quanLy.dungLuongNen();
        System.out.println("[Máy chủ] Đã lưu thời khoá biểu và dừng máy chủ an toàn.");
    }

    public QuanLyThoiKhoaBieu getQuanLy() {
        return quanLy;
    }

    public static void main(String[] args) {
        int cong = CONG_MAC_DINH;
        if (args.length >= 1) {
            try {
                cong = Integer.parseInt(args[0]);
            } catch (NumberFormatException ignored) {
            }
        }
        ThoiKhoaBieuServer server = new ThoiKhoaBieuServer(cong, Path.of("data"));
        server.khoiChay();
    }
}
