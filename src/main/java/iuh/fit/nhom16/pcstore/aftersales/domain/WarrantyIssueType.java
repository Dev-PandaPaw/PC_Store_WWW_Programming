package iuh.fit.nhom16.pcstore.aftersales.domain;

public enum WarrantyIssueType {
    HARDWARE_DEFECT("Lỗi phần cứng / hoạt động chập chờn"),
    NO_POWER("Không lên nguồn / không khởi động"),
    DISPLAY_OR_NOISE("Lỗi hiển thị / quá nhiệt / tiếng ồn bất thường"),
    DOA_EXCHANGE("Lỗi kỹ thuật ngay khi nhận hàng (DOA)"),
    OTHER("Lỗi kỹ thuật khác");

    private final String labelVi;

    WarrantyIssueType(String labelVi) {
        this.labelVi = labelVi;
    }

    public String labelVi() {
        return labelVi;
    }
}
