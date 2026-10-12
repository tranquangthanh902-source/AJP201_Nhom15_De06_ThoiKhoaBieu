package vn.dau.cntt.tkb.model;

/**
 * Enum ThuTrongTuan (Chương 6 - An toàn dữ liệu với Enum nâng cao).
 * Mỗi hằng số enum mang dữ liệu riêng (số thứ tự ngày, tên hiển thị tiếng Việt)
 * và có hành vi chuyển đổi từ chuỗi/số sang Enum an toàn.
 */
public enum ThuTrongTuan {
    THU_2(2, "Thứ Hai"),
    THU_3(3, "Thứ Ba"),
    THU_4(4, "Thứ Tư"),
    THU_5(5, "Thứ Năm"),
    THU_6(6, "Thứ Sáu"),
    THU_7(7, "Thứ Bảy"),
    CHU_NHAT(8, "Chủ Nhật");

    private final int soThu;
    private final String tenHienThi;

    ThuTrongTuan(int soThu, String tenHienThi) {
        this.soThu = soThu;
        this.tenHienThi = tenHienThi;
    }

    public int getSoThu() {
        return soThu;
    }

    public String getTenHienThi() {
        return tenHienThi;
    }

    /**
     * Chuyển đổi linh hoạt từ chuỗi nhập vào (ví dụ: "2", "T2", "THU_2", "CN", "8")
     * sang hằng số ThuTrongTuan tương ứng bằng biểu thức switch (Chương 6).
     */
    public static ThuTrongTuan tuChuoi(String input) {
        if (input == null || input.isBlank()) {
            throw new IllegalArgumentException("Thứ trong tuần không được để trống");
        }
        String chuanHoa = input.trim().toUpperCase();
        return switch (chuanHoa) {
            case "2", "T2", "THU2", "THU_2" -> THU_2;
            case "3", "T3", "THU3", "THU_3" -> THU_3;
            case "4", "T4", "THU4", "THU_4" -> THU_4;
            case "5", "T5", "THU5", "THU_5" -> THU_5;
            case "6", "T6", "THU6", "THU_6" -> THU_6;
            case "7", "T7", "THU7", "THU_7" -> THU_7;
            case "8", "CN", "CHUNHAT", "CHU_NHAT" -> CHU_NHAT;
            default -> throw new IllegalArgumentException(
                    "Thứ không hợp lệ: '" + input + "' (hãy nhập từ 2 đến 8 hoặc T2..T7, CN)");
        };
    }
}
