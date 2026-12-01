package iuh.fit.nhom16.pcstore.sales;

import iuh.fit.nhom16.pcstore.configuration.web.RestExceptionHandler;
import iuh.fit.nhom16.pcstore.sales.controller.AdminVoucherController;
import iuh.fit.nhom16.pcstore.sales.dto.VoucherAdminDtos.Settings;
import iuh.fit.nhom16.pcstore.sales.repository.OrderRepository;
import iuh.fit.nhom16.pcstore.sales.repository.OrderRepository.Voucher;
import iuh.fit.nhom16.pcstore.sales.security.OrderActorResolver;
import iuh.fit.nhom16.pcstore.sales.service.VoucherAdminService;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.UUID;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminVoucherControllerTest {
    private static final String PATH = "/api/v1/admin/vouchers";
    private static final String REQUEST = """
            {"code":"PC-10","settings":{"description":"Giảm giá PC","discountValue":%s,
              "minOrderSubtotal":1000000,"maxDiscountAmount":200000,"usageLimit":50,"perUserLimit":1,
              "active":true,"startsAt":"2026-12-01T00:00:00Z","expiresAt":"2026-12-03T00:00:00Z"}}
            """;

    @Test
    void validatesPercentAndCreatesVoucherFromJson() throws Exception {
        UUID actor = UUID.randomUUID();
        OrderActorResolver actors = mock(OrderActorResolver.class);
        OrderRepository orders = mock(OrderRepository.class);
        when(actors.resolve(isNull(), any())).thenReturn(actor);
        when(orders.createPercentVoucher(eq("PC-10"), any())).thenAnswer(invocation -> {
            Settings settings = invocation.getArgument(1);
            return new Voucher("PC-10", settings.description(), "PERCENT", settings.discountValue(),
                    settings.minOrderSubtotal(), settings.maxDiscountAmount(), settings.usageLimit(),
                    0, settings.perUserLimit(), settings.active(), settings.startsAt(), settings.expiresAt(), 0);
        });
        MockMvc mvc = MockMvcBuilders
                .standaloneSetup(new AdminVoucherController(new VoucherAdminService(orders, actors), actors))
                .setControllerAdvice(new RestExceptionHandler())
                .build();

        for (String discount : new String[]{"0", "100.01", "1.234"}) {
            mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(REQUEST.formatted(discount)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.invalidParams['settings.discountValue']").exists());
        }
        verifyNoInteractions(orders);

        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(REQUEST.formatted("12.5")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("PC-10"))
                .andExpect(jsonPath("$.discountValue").value(12.5));
        verify(actors).require(actor, "ADMIN");
    }
}
