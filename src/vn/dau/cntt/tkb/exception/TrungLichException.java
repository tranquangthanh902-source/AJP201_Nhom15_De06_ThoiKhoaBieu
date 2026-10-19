package vn.dau.cntt.tkb.exception;

import vn.dau.cntt.tkb.model.KhungGio;
import vn.dau.cntt.tkb.model.Lich;

import java.util.Optional;

/**
 * Ngoại lệ tự định nghĩa TrungLichException (Luật chung mục 1.2 & Chương 6 - Trang 19).
 *
 * Kế thừa Exception (Checked Exception) để buộc tầng dịch vụ và tầng xử lý lệnh mạng
 * phải bắt và phản hồi rõ nguyên nhân trùng lịch (trùng phòng, trùng giảng viên, hay trùng lớp)
 * kèm theo khung giờ gợi ý thay thế gần nhất (Mục Mở rộng Đề 06).
 */
public class TrungLichException extends Exception {
    private final String loaiTrung;
    private final Lich lichBiTrung;
    private final KhungGio khungGioGoiY;

    public TrungLichException(String loaiTrung, String thongDiep, Lich lichBiTrung, KhungGio khungGioGoiY) {
        super(thongDiep);
        this.loaiTrung = loaiTrung;
        this.lichBiTrung = lichBiTrung;
        this.khungGioGoiY = khungGioGoiY;
    }

    public String getLoaiTrung() {
        return loaiTrung;
    }

    public Lich getLichBiTrung() {
        return lichBiTrung;
    }

    /**
     * Dùng Optional<KhungGio> (Chương 6 - Trang 13, 14) để tránh lỗi NullPointerException
     * trong trường hợp phòng đã kín toàn bộ tuần không còn khung giờ trống nào để gợi ý.
     */
    public Optional<KhungGio> getKhungGioGoiY() {
        return Optional.ofNullable(khungGioGoiY);
    }
}
