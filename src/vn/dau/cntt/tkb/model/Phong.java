package vn.dau.cntt.tkb.model;

import java.util.Objects;

/**
 * Lớp Phong (Chương 3 & Kỹ thuật bắt buộc Đề 06: làm khoá trong Map<Phong, List<Lich>>).
 *
 * LƯU Ý QUAN TRỌNG VỀ HỢP ĐỒNG equals() VÀ hashCode() (Chương 3 - Trang 23, 24):
 * Vì Phong được dùng làm khoá (Key) trong cấu trúc Map<Phong, List<Lich>>,
 * hai đối tượng Phong có cùng mã phòng (ví dụ "A201" chuẩn hoá in hoa) phải được coi là cùng một phòng,
 * kể cả khi tạo từ các luồng máy khách khác nhau.
 * Do đó ta bắt buộc ghi đè cả equals() và hashCode() dựa trên trường bất biến `maPhong`.
 */
public final class Phong implements Comparable<Phong> {
    private final String maPhong;
    private final String toaNha;
    private final int sucChua;

    public Phong(String maPhong, String toaNha, int sucChua) {
        if (maPhong == null || maPhong.isBlank()) {
            throw new IllegalArgumentException("Mã phòng không được để trống");
        }
        this.maPhong = maPhong.trim().toUpperCase();
        this.toaNha = (toaNha == null || toaNha.isBlank())
                ?layToaNhaTuMa(this.maPhong)
                : toaNha.trim().toUpperCase();
        this.sucChua = Math.max(sucChua, 30);
    }

    public Phong(String maPhong) {
        this(maPhong, null, 60);
    }

    private static String layToaNhaTuMa(String ma) {
        return ma.length() > 0 && Character.isLetter(ma.charAt(0))
                ? "Tòa " + ma.charAt(0)
                : "Khu Trung Tâm";
    }

    public String getMaPhong() {
        return maPhong;
    }

    public String getToaNha() {
        return toaNha;
    }

    public int getSucChua() {
        return sucChua;
    }

    /**
     * Hợp đồng equals: Hai phòng bằng nhau khi và chỉ khi có cùng mã phòng (đã chuẩn hoá).
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Phong phong)) return false; // Pattern matching instanceof (Chương 6)
        return Objects.equals(this.maPhong, phong.maPhong);
    }

    /**
     * Hợp đồng hashCode: Phải tính băm trên cùng trường `maPhong` dùng trong equals()
     * để HashMap định vị đúng ngăn chứa (bucket).
     */
    @Override
    public int hashCode() {
        return Objects.hash(maPhong);
    }

    @Override
    public int compareTo(Phong other) {
        return this.maPhong.compareTo(other.maPhong);
    }

    @Override
    public String toString() {
        return maPhong + " (" + toaNha + ", " + sucChua + " chỗ)";
    }
}
