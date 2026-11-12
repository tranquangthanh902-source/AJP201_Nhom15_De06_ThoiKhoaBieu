package vn.dau.cntt.tkb;

import vn.dau.cntt.tkb.client.ThoiKhoaBieuClient;
import vn.dau.cntt.tkb.server.ThoiKhoaBieuServer;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/**
 * Điểm vào chính (Main Entry Point) khi đóng gói thành tệp JAR thực thi (`thoi-khoa-bieu.jar`).
 *
 * Cách chạy:
 * 1. `java -jar thoi-khoa-bieu.jar server [cổng]` -> Khởi chạy Máy chủ TCP đa luồng.
 * 2. `java -jar thoi-khoa-bieu.jar client [host] [cổng]` -> Khởi chạy Máy khách TCP tương tác.
 * 3. `java -jar thoi-khoa-bieu.jar demo` (hoặc không truyền tham số) ->
 *    Tự động bật Máy chủ TCP trên luồng nền, chạy trọn bộ kịch bản kiểm thử nhiều Khoa gửi lịch đồng thời,
 *    xuất tệp Thời khoá biểu định kỳ và hiển thị kết quả trực quan ngay trên màn hình.
 */
public class Main {

    public static void main(String[] args) throws Exception {
        // Cài đặt luồng xuất chuẩn UTF-8 để hiển thị tiếng Việt có dấu chính xác trên Windows
        System.setOut(new PrintStream(System.out, true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(System.err, true, StandardCharsets.UTF_8));

        String cheDo = (args.length > 0) ? args[0].trim().toLowerCase() : "demo";

        switch (cheDo) {
            case "server" -> {
                String[] serverArgs = (args.length > 1) ? new String[]{args[1]} : new String[0];
                ThoiKhoaBieuServer.main(serverArgs);
            }
            case "client" -> {
                String[] clientArgs = new String[Math.max(0, args.length - 1)];
                if (args.length > 1) {
                    System.arraycopy(args, 1, clientArgs, 0, args.length - 1);
                }
                ThoiKhoaBieuClient.main(clientArgs);
            }
            case "demo" -> chayFullDemoTuDong();
            default -> {
                System.out.println("Cách dùng: java -jar thoi-khoa-bieu.jar [server | client | demo]");
                chayFullDemoTuDong();
            }
        }
    }

    private static void chayFullDemoTuDong() throws Exception {
        int congDemo = ThoiKhoaBieuServer.CONG_MAC_DINH;
        ThoiKhoaBieuServer server = new ThoiKhoaBieuServer(congDemo, Path.of("data"));

        Thread luongServer = new Thread(server::khoiChay, "Server-Main-Thread");
        luongServer.setDaemon(true);
        luongServer.start();

        // Đợi máy chủ mở cổng lắng nghe xong
        Thread.sleep(600);

        ThoiKhoaBieuClient client = new ThoiKhoaBieuClient("localhost", congDemo);
        client.chayKichBanMoPhongDongThoi();

        // Xuất tệp báo cáo cập nhật ngay sau kịch bản thử nghiệm
        server.getQuanLy().xuatThoiKhoaBieuRaTep();
        System.out.println("\n[Hoàn tất Demo] Đã xuất tệp Thời khoá biểu tại:");
        System.out.println("  - CSV : " + server.getQuanLy().getTepCsv().toAbsolutePath());
        System.out.println("  - TXT : " + server.getQuanLy().getTepBaoCaoTxt().toAbsolutePath());
        server.dungMayChu();
    }
}
