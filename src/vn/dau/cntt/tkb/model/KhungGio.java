package vn.dau.cntt.tkb.model;

import java.util.Comparator;
import java.util.Objects;

/**
 * Record KhungGio (Kỹ thuật bắt buộc Đề 06 & Chương 6).
 *
 * Vì sao dùng record?
 * - Khung giờ gồm (thu, tietBatDau, tietKetThuc) là dữ liệu bất biến (immutable).
 * - Trình biên dịch tự sinh trường private final, constructor, accessor thu(), tietBatDau(), tietKetThuc(),
 *   cùng equals(), hashCode() và toString() chuẩn xác.
 * - Cài đặt Comparable<KhungGio> để sắp xếp tự nhiên theo thứ trong tuần, tiết bắt đầu, tiết kết thúc.
 */
public record KhungGio(ThuTrongTuan thu, int tietBatDau, int tietKetThuc) implements Comparable<KhungGio> {

    public static final int TIET_TOI_THIEU = 1;
    public static final int TIET_TOI_DA = 12;

    /**
     * Hàm dựng gọn (Compact Canonical Constructor - Chương 6):
     * Kiểm tra tính hợp lệ của dữ liệu ngay trước khi gán vào các trường final.
     */
    public KhungGio {
        Objects.requireNonNull(thu, "Thứ trong tuần không được null");
        if (tietBatDau < TIET_TOI_THIEU || tietKetThuc > TIET_TOI_DA) {
            throw new IllegalArgumentException(
                    "Tiết học phải nằm trong khoảng từ " + TIET_TOI_THIEU + " đến " + TIET_TOI_DA
                    + " (nhận được: " + tietBatDau + "-" + tietKetThuc + ")");
        }
        if (tietKetThuc < tietBatDau) {
            throw new IllegalArgumentException(
                    "Tiết kết thúc (" + tietKetThuc + ") không được nhỏ hơn tiết bắt đầu (" + tietBatDau + ")");
        }
    }

    /**
     * KỸ THUẬT BẮT BUỘC ĐỀ 06: Phương thức kiểm tra hai khung giờ có giao nhau (trùng giờ) hay không.
     * Hai khung giờ giao nhau khi:
     * 1. Cùng một ngày (thứ trong tuần).
     * 2. Khoảng tiết [tietBatDau, tietKetThuc] có ít nhất 1 tiết chung:
     *    tức là this.tietBatDau <= other.tietKetThuc VÀ other.tietBatDau <= this.tietKetThuc.
     *
     * @param other Khung giờ cần đối chiếu
     * @return true nếu hai khung giờ đè lên nhau, false nếu tách rời
     */
    public boolean giaoNhau(KhungGio other) {
        if (other == null || this.thu != other.thu) {
            return false;
        }
        return this.tietBatDau <= other.tietKetThuc && other.tietBatDau <= this.tietKetThuc;
    }

    /**
     * Tính số tiết của khung giờ này.
     */
    public int soTiet() {
        return tietKetThuc - tietBatDau + 1;
    }

    /**
     * Bộ so sánh nhiều tiêu chí (Comparator - Chương 3):
     * Sắp xếp theo Thứ tăng dần -> Tiết bắt đầu tăng dần -> Tiết kết thúc tăng dần.
     */
    public static final Comparator<KhungGio> BO_SO_SANH = Comparator
            .comparingInt((KhungGio kg) -> kg.thu.getSoThu())
            .thenComparingInt(KhungGio::tietBatDau)
            .thenComparingInt(KhungGio::tietKetThuc);

    @Override
    public int compareTo(KhungGio other) {
        return BO_SO_SANH.compare(this, other);
    }

    @Override
    public String toString() {
        return thu.name() + "(Tiết " + tietBatDau + "-" + tietKetThuc + ")";
    }
}
