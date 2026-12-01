package iuh.fit.nhom16.pcstore.aftersales.domain;

public enum WarrantyServiceMethod {
    COURIER("Thu hồi / trả bảo hành qua đơn vị vận chuyển"),
    STORE_PICKUP("Mang trực tiếp đến showroom PixelCore");

    private final String labelVi;

    WarrantyServiceMethod(String labelVi) {
        this.labelVi = labelVi;
    }

    public String labelVi() {
        return labelVi;
    }
}
