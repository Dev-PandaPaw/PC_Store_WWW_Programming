package iuh.fit.nhom16.pcstore.advisory;

import iuh.fit.nhom16.pcstore.advisory.domain.BuildCompatibility;
import iuh.fit.nhom16.pcstore.ai.CriteriaParser;
import iuh.fit.nhom16.pcstore.catalog.api.RecommendationCatalog.Item;

import java.util.*;

final class BuildRules {
    enum Status { COMPATIBLE, INCOMPATIBLE, UNKNOWN }

    record Check(String label, Status status, String detail, List<String> categories, List<String> rules) {
        Check(String label, Status status, String detail, List<String> categories) {
            this(label, status, detail, categories, List.of());
        }
    }

    static Item part(List<Item> items, String category) {
        return items.stream().filter(item -> category.equals(item.product().category())).findFirst().orElse(null);
    }

    static Object verified(Item item, String key) {
        if (item == null || !(item.componentSpecs().get("verified_fields") instanceof Collection<?> fields) || !fields.contains(key)) return null;
        return item.componentSpecs().get(key);
    }

    static Double number(Object value) {
        if (value == null) return null;
        try {
            double parsed = Double.parseDouble(value.toString());
            return Double.isFinite(parsed) && parsed >= 0 ? parsed : null;
        } catch (NumberFormatException error) { return null; }
    }

    static boolean matchesMinimum(Item item, RequirementResolver.HardwarePlan plan) {
        return switch (item.product().category()) {
            case "cpu" -> notBelow(item, "cores", plan.minimumCpuCores());
            case "ram" -> notBelow(item, "capacity_gb", plan.minimumRamGb());
            case "vga" -> notBelow(item, "vram_gb", plan.minimumVramGb())
                    && (plan.requiredGpuBrand() == null || gpuBrandMatches(item.product().name(), plan.requiredGpuBrand()));
            default -> true;
        };
    }

    static boolean gpuBrandMatches(String text, String expected) {
        String pattern = expected.equals("nvidia") ? "nvidia|geforce|rtx|gtx" : "radeon|rx\\s*\\d{4}";
        return CriteriaParser.normalize(text).matches("(?s).*\\b(?:" + pattern + ")\\b.*");
    }

    private static boolean notBelow(Item item, String key, int minimum) {
        Double actual = number(item.componentSpecs().get(key));
        return actual == null || actual >= minimum;
    }

    static boolean canUseIntegratedGraphics(List<Item> items, RequirementResolver.HardwarePlan plan) {
        if (plan.requireDedicatedGpu() || plan.minimumVramGb() > 0) return false;
        Item cpu = part(items, "cpu"), board = part(items, "mainboard");
        Object graphics = verified(cpu, "integrated_graphics");
        Object ports = verified(board, "display_outputs");
        return graphics != null && (Boolean.TRUE.equals(graphics) || graphics instanceof String value
                && CriteriaParser.normalize(value).matches(".*\\b(uhd|radeon|iris|vega)\\b.*"))
                && (Boolean.TRUE.equals(verified(board, "has_display_output")) || ports instanceof Collection<?> values
                && values.stream().anyMatch(port -> CriteriaParser.normalize(port.toString()).matches(".*(hdmi|displayport|\\bdp\\b|\\bdvi\\b|\\bvga\\b).*")));
    }

    static boolean valid(List<Item> items) {
        if (!BuildCompatibility.valid(items)) return false;
        var cpu = part(items, "cpu"); var board = part(items, "mainboard"); var gpu = part(items, "vga");
        var psu = part(items, "psu"); var pcCase = part(items, "case");
        if (cpu != null && board != null && firmware(cpu, board) == Status.INCOMPATIBLE) return false;
        if (gpu != null && Boolean.FALSE.equals(verified(board, "has_pcie_x16_slot"))) return false;
        if (exceeds(gpu, "thickness_mm", pcCase, "max_gpu_thickness_mm")) return false;
        if (Boolean.FALSE.equals(verified(board, "selected_storage_lane_configuration_supported"))) return false;
        Double cpuPower = number(verified(cpu, "max_power_w"));
        Double gpuPower = gpu == null ? Double.valueOf(0) : number(verified(gpu, "board_power_w"));
        Double supply = number(verified(psu, "wattage_w"));
        Double ancillary = number(verified(pcCase, "max_ancillary_load_w"));
        return cpuPower == null || gpuPower == null || supply == null
                || cpuPower + gpuPower + (ancillary == null ? 0 : ancillary) < supply;
    }

    private static boolean exceeds(Item part, String dimension, Item host, String limit) {
        Double value = number(verified(part, dimension)), ceiling = number(verified(host, limit));
        return value != null && ceiling != null && value > ceiling;
    }

    private static Status firmware(Item cpu, Item mainboard) {
        Object unsupported = verified(mainboard, "unsupported_cpu_models");
        String model = CriteriaParser.normalize(Objects.toString(cpu.componentSpecs().get("model"), cpu.product().name()));
        if (unsupported instanceof Collection<?> models && models.stream().anyMatch(value -> model.equals(CriteriaParser.normalize(value.toString())))) {
            return Status.INCOMPATIBLE;
        }
        Object supported = verified(mainboard, "installed_bios_supported_cpu_models");
        return supported instanceof Collection<?> models && models.stream().anyMatch(value -> model.equals(CriteriaParser.normalize(value.toString())))
                ? Status.COMPATIBLE : Status.UNKNOWN;
    }

    static List<Check> checks(List<Item> items, RequirementResolver.HardwarePlan plan) {
        Item cpu = part(items, "cpu"), board = part(items, "mainboard"), gpu = part(items, "vga");
        List<Check> result = new ArrayList<>();
        List<List<String>> categories = List.of(List.of("cpu", "mainboard"), List.of("cpu", "mainboard", "ram"),
                List.of("vga", "psu", "mainboard"), List.of("vga", "psu", "case", "mainboard"),
                List.of("cpu", "case", "cooling", "ram"), List.of("storage", "mainboard"));
        var existing = BuildCompatibility.checks(items);
        var rules = List.of(List.of("CR01"), List.of("CR03", "CR04", "CR05"), List.of("CR09"),
                List.of("CR10", "CR11"), List.of("CR12", "CR13", "CR14"), List.of("CR15"));
        for (int i = 0; i < existing.size(); i++) {
            if (gpu == null && (i == 2 || i == 3)) continue;
            var check = existing.get(i);
            result.add(new Check(check.label(), check.status().equals("passed") ? Status.COMPATIBLE : Status.UNKNOWN,
                    check.detail(), categories.get(i), rules.get(i)));
        }
        Status bios = firmware(cpu, board);
        result.add(new Check("BIOS và CPU", bios, bios == Status.COMPATIBLE ? "Danh sách hỗ trợ của BIOS đang cài có CPU đã chọn."
                : "Cần đối chiếu phiên bản BIOS thực tế với CPU trước khi lắp.", List.of("cpu", "mainboard"), List.of("CR02")));
        if (gpu != null) {
            boolean slot = Boolean.TRUE.equals(verified(board, "has_pcie_x16_slot"));
            result.add(new Check("Khe GPU", slot ? Status.COMPATIBLE : Status.UNKNOWN,
                    slot ? "Mainboard có khe PCIe dạng x16." : "Cần đối chiếu khe PCIe của mainboard.", List.of("vga", "mainboard"), List.of("CR06")));
            boolean dimensions = number(verified(gpu, "thickness_mm")) != null && number(verified(part(items, "case"), "max_gpu_thickness_mm")) != null
                    && number(verified(gpu, "length_mm")) != null && number(verified(part(items, "case"), "max_gpu_length_mm")) != null;
            result.add(new Check("Kích thước GPU", dimensions ? Status.COMPATIBLE : Status.UNKNOWN,
                    dimensions ? "Chiều dài và độ dày GPU nằm trong giới hạn vỏ theo thông số đã xác minh."
                            : "Cần đối chiếu chiều dài, độ dày GPU và khoảng trống còn lại trong vỏ.", List.of("vga", "case"), List.of("CR07")));
        } else {
            result.add(new Check("Xuất hình tích hợp", Status.COMPATIBLE,
                    "CPU có đồ họa tích hợp và mainboard có cổng xuất hình đã xác minh.", List.of("cpu", "mainboard"), List.of("CR17")));
            result.add(new Check("Nguồn và kích thước khi dùng đồ họa tích hợp", Status.UNKNOWN,
                    "Cần đối chiếu đầu ATX/EPS, tải dự kiến và khoảng trống của nguồn trong vỏ.", List.of("psu", "cpu", "mainboard", "case"), List.of("CR09", "CR10", "CR11")));
        }
        boolean lanes = Boolean.TRUE.equals(verified(board, "selected_storage_lane_configuration_supported"));
        result.add(new Check("Chia sẻ làn lưu trữ", lanes ? Status.COMPATIBLE : Status.UNKNOWN,
                lanes ? "Cấu hình ổ lưu trữ được xác minh không xung đột chia sẻ làn."
                        : "Cần kiểm tra chia sẻ làn M.2, SATA và PCIe theo tài liệu mainboard.", List.of("storage", "mainboard"), List.of("CR16")));
        boolean powerData = number(verified(cpu, "max_power_w")) != null && (gpu == null || number(verified(gpu, "board_power_w")) != null)
                && number(verified(part(items, "psu"), "wattage_w")) != null
                && number(verified(part(items, "case"), "max_ancillary_load_w")) != null;
        result.add(new Check("Công suất toàn hệ thống", powerData ? Status.COMPATIBLE : Status.UNKNOWN,
                powerData ? "Nguồn đáp ứng tổng tải tối đa đã đối chiếu; tải đột biến phụ thuộc thiết bị và cấu hình thực tế."
                        : "Các xung đột công suất đã biết đã được loại. Tải thực tế, tải đột biến và công suất của thiết bị đi kèm cần đối chiếu riêng.",
                List.of("cpu", "vga", "psu"), List.of("CR08")));
        result.add(new Check("Nhiệt độ khi chạy tác vụ", Status.UNKNOWN,
                "Cần xác minh tải dự kiến, hiệu quả của tản và luồng gió trong vỏ sau khi lắp.", List.of("cpu", "cooling", "case"), List.of("CR18")));
        minimumCheck(result, part(items, "ram"), "capacity_gb", plan.minimumRamGb(), "RAM tối thiểu theo workload", " GB");
        minimumCheck(result, cpu, "cores", plan.minimumCpuCores(), "Số nhân tối thiểu theo workload", " nhân");
        minimumCheck(result, gpu, "vram_gb", plan.minimumVramGb(), "VRAM tối thiểu theo workload", " GB");
        for (var workload : plan.workloads()) {
            String reminder = switch (workload.id()) {
                case "BLENDER" -> "Cần đối chiếu tập lệnh CPU, API đồ họa và renderer của phiên bản Blender dự định dùng.";
                case "VALORANT" -> "Cần đối chiếu CPU, GPU, Windows và driver theo mức yêu cầu Riot công bố.";
                case "DOCKER", "ANDROID_STUDIO" -> "Cần xác minh hỗ trợ ảo hóa và cấu hình BIOS nếu chạy Docker Desktop hoặc Emulator.";
                case "PHOTOSHOP" -> "Cần đối chiếu driver, API đồ họa và dung lượng trống theo phiên bản Photoshop.";
                case "LOCAL_AI" -> "Cần biết mô hình, lượng tử hóa và độ dài ngữ cảnh để đối chiếu VRAM.";
                default -> null;
            };
            if (reminder != null) result.add(new Check("Điều kiện " + workload.label(), Status.UNKNOWN, reminder, List.of("cpu", "vga", "ram")));
        }
        return List.copyOf(result);
    }

    private static void minimumCheck(List<Check> checks, Item item, String key, int minimum, String label, String unit) {
        if (minimum == 0 || item == null) return;
        boolean known = number(verified(item, key)) != null;
        checks.add(new Check(label, known ? Status.COMPATIBLE : Status.UNKNOWN,
                (known ? "Đã xác minh ngưỡng " : "Cần xác minh ngưỡng ") + minimum + unit + ".",
                List.of(item.product().category())));
    }

    private BuildRules() {}
}
