package iuh.fit.nhom16.pcstore.catalog.domain;

import java.util.Locale;
import java.util.Map;

/**
 * Standard default warranty durations (in months) per catalog category slug.
 */
public final class CategoryWarrantyPolicy {

    public static final short FALLBACK_WARRANTY_MONTHS = 24;

    private static final Map<String, Short> DEFAULTS_BY_SLUG = Map.ofEntries(
            Map.entry("case", (short) 12),
            Map.entry("mouse", (short) 24),
            Map.entry("keyboard", (short) 24),
            Map.entry("cooling", (short) 24),
            Map.entry("pc-office", (short) 24),
            Map.entry("pc-gaming", (short) 36),
            Map.entry("pc-workstation", (short) 36),
            Map.entry("cpu", (short) 36),
            Map.entry("mainboard", (short) 36),
            Map.entry("vga", (short) 36),
            Map.entry("monitor", (short) 36),
            Map.entry("psu", (short) 36),
            Map.entry("storage", (short) 36),
            Map.entry("ram", (short) 60)
    );

    private CategoryWarrantyPolicy() {
    }

    public static short defaultMonthsForCategory(String categorySlug) {
        if (categorySlug == null || categorySlug.isBlank()) {
            return FALLBACK_WARRANTY_MONTHS;
        }
        return DEFAULTS_BY_SLUG.getOrDefault(
                categorySlug.trim().toLowerCase(Locale.ROOT),
                FALLBACK_WARRANTY_MONTHS
        );
    }

    public static short resolveWarrantyMonths(Short configuredMonths, String categorySlug) {
        if (configuredMonths != null && configuredMonths > 0) {
            return configuredMonths;
        }
        return defaultMonthsForCategory(categorySlug);
    }

    public static short resolveWarrantyMonths(Short configuredMonths, Category category) {
        return resolveWarrantyMonths(configuredMonths, category == null ? null : category.getSlug());
    }
}
