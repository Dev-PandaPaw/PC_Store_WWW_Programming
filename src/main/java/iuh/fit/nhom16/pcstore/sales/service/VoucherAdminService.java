package iuh.fit.nhom16.pcstore.sales.service;

import iuh.fit.nhom16.pcstore.sales.dto.VoucherAdminDtos.CreateRequest;
import iuh.fit.nhom16.pcstore.sales.dto.VoucherAdminDtos.Settings;
import iuh.fit.nhom16.pcstore.sales.dto.VoucherAdminDtos.UpdateRequest;
import iuh.fit.nhom16.pcstore.sales.exception.OrderException;
import iuh.fit.nhom16.pcstore.sales.repository.OrderRepository;
import iuh.fit.nhom16.pcstore.sales.repository.OrderRepository.Voucher;
import iuh.fit.nhom16.pcstore.sales.security.OrderActorResolver;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
@Transactional
public class VoucherAdminService {
    private static final int PAGE_SIZE = 20;
    private static final Pattern VOUCHER_CODE = Pattern.compile("[A-Z0-9][A-Z0-9_-]{0,49}");

    private final OrderRepository orders;
    private final OrderActorResolver actors;

    public record VoucherPage(List<Voucher> items, boolean hasNext) {}

    public VoucherAdminService(OrderRepository orders, OrderActorResolver actors) {
        this.orders = orders;
        this.actors = actors;
    }

    @Transactional(readOnly = true)
    public VoucherPage list(UUID actor, String query, int page) {
        actors.require(actor, "ADMIN");
        if (page < 0 || page > 100_000 || query.length() > 255) {
            throw OrderException.badRequest("VOUCHER_SEARCH_INVALID", "Trang hoặc từ khóa tìm kiếm không hợp lệ.");
        }
        List<Voucher> matches = orders.percentVouchers(query.trim().toLowerCase(Locale.ROOT),
                page * PAGE_SIZE, PAGE_SIZE + 1);
        boolean hasNext = matches.size() > PAGE_SIZE;
        return new VoucherPage(hasNext ? matches.subList(0, PAGE_SIZE) : matches, hasNext);
    }

    public Voucher create(UUID actor, CreateRequest request) {
        actors.require(actor, "ADMIN");
        String code = normalizeCode(request.code());
        validatePeriod(request.settings());
        return orders.createPercentVoucher(code, request.settings());
    }

    public Voucher update(UUID actor, String code, UpdateRequest request) {
        actors.require(actor, "ADMIN");
        String normalizedCode = normalizeCode(code);
        validatePeriod(request.settings());
        return orders.updatePercentVoucher(normalizedCode, request.version(), request.settings());
    }

    private static String normalizeCode(String code) {
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        if (!VOUCHER_CODE.matcher(normalized).matches()) {
            throw OrderException.badRequest("VOUCHER_CODE_INVALID",
                    "Mã phải bắt đầu bằng chữ hoặc số và chỉ chứa chữ, số, dấu gạch ngang hoặc gạch dưới.");
        }
        return normalized;
    }

    private static void validatePeriod(Settings settings) {
        if (!settings.expiresAt().isAfter(settings.startsAt())) {
            throw OrderException.badRequest("VOUCHER_PERIOD_INVALID", "Thời điểm kết thúc phải sau thời điểm bắt đầu.");
        }
    }
}
