package iuh.fit.nhom16.pcstore.aftersales;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import iuh.fit.nhom16.pcstore.aftersales.application.WarrantyImageStorage;
import iuh.fit.nhom16.pcstore.aftersales.application.WarrantyService;
import iuh.fit.nhom16.pcstore.aftersales.web.WarrantyController;
import iuh.fit.nhom16.pcstore.configuration.security.SecurityConfig;
import iuh.fit.nhom16.pcstore.configuration.web.RestExceptionHandler;
import iuh.fit.nhom16.pcstore.identity.model.AuthenticatedAccount;
import iuh.fit.nhom16.pcstore.sales.dto.OrderDtos.Account;
import iuh.fit.nhom16.pcstore.sales.security.OrderActorResolver;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class WarrantyControllerTest {

    private static final UUID CUSTOMER_ID = UUID.randomUUID();

    @TempDir
    static Path tempDir;

    private AnnotationConfigWebApplicationContext context;
    private MockMvc mvc;
    private StubWarrantyService warrantyService;
    private StubOrderActorResolver actors;
    private final ObjectMapper mapper = new ObjectMapper();

    static class StubWarrantyService extends WarrantyService {
        final AtomicInteger verifyCustomerCalls = new AtomicInteger();
        final AtomicReference<UUID> lastVerifiedActor = new AtomicReference<>();
        RuntimeException nextVerifyError;

        StubWarrantyService() {
            super(null, null, null, null, null, null, null, null);
        }

        @Override
        public void verifyCustomer(UUID actorId) {
            verifyCustomerCalls.incrementAndGet();
            lastVerifiedActor.set(actorId);
            if (nextVerifyError != null) {
                throw nextVerifyError;
            }
        }
    }

    static class StubOrderActorResolver extends OrderActorResolver {
        final AtomicInteger directRequireCalls = new AtomicInteger();

        StubOrderActorResolver() {
            super(null, null);
        }

        @Override
        public UUID resolve(Authentication authentication, HttpSession session) {
            return CUSTOMER_ID;
        }

        @Override
        public Account require(UUID id, String role) {
            directRequireCalls.incrementAndGet();
            throw new AssertionError("Controller upload must verify via transactional WarrantyService.verifyCustomer");
        }
    }

    @Configuration
    @EnableWebMvc
    @Import({SecurityConfig.class, WarrantyController.class, RestExceptionHandler.class})
    static class Config {
        @Bean StubWarrantyService warrantyService() { return new StubWarrantyService(); }
        @Bean WarrantyImageStorage warrantyImageStorage() { return new WarrantyImageStorage(tempDir.toString()); }
        @Bean StubOrderActorResolver orderActorResolver() { return new StubOrderActorResolver(); }
        @Bean UserDetailsService userDetailsService() { return new InMemoryUserDetailsManager(); }
    }

    @BeforeEach
    void setUp() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(Config.class);
        context.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        warrantyService = context.getBean(StubWarrantyService.class);
        actors = context.getBean(StubOrderActorResolver.class);
    }

    @AfterEach
    void tearDown() {
        context.close();
        SecurityContextHolder.clearContext();
    }

    private static UsernamePasswordAuthenticationToken customerAuth() {
        return UsernamePasswordAuthenticationToken.authenticated(
                new AuthenticatedAccount(CUSTOMER_ID, "buyer@example.com"),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER"))
        );
    }

    @Test
    void uploadAndReadImageDelegatesVerificationThroughTransactionalService() throws Exception {
        byte[] validPng = new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 1};
        MockMultipartFile file = new MockMultipartFile("file", "defect.png", MediaType.IMAGE_PNG_VALUE, validPng);

        mvc.perform(multipart("/api/warranties/images").file(file).with(csrf()))
                .andExpect(status().isUnauthorized());

        MvcResult created = mvc.perform(multipart("/api/warranties/images")
                        .file(file)
                        .with(authentication(customerAuth()))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.url").isString())
                .andReturn();

        assertEquals(1, warrantyService.verifyCustomerCalls.get());
        assertEquals(CUSTOMER_ID, warrantyService.lastVerifiedActor.get());
        assertEquals(0, actors.directRequireCalls.get());

        JsonNode body = mapper.readTree(created.getResponse().getContentAsString());
        String url = body.get("url").asText();
        assertTrue(url.startsWith("/api/warranties/images/"));

        mvc.perform(get(url).with(authentication(customerAuth())))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(validPng));
    }

    @Test
    void oversizedWarrantyUploadReturnsWarrantyProblemDetail() throws Exception {
        byte[] validPng = new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 1};
        MockMultipartFile file = new MockMultipartFile("file", "huge.png", MediaType.IMAGE_PNG_VALUE, validPng);
        warrantyService.nextVerifyError = new MaxUploadSizeExceededException(5L * 1024 * 1024);

        mvc.perform(multipart("/api/warranties/images")
                        .file(file)
                        .with(authentication(customerAuth()))
                        .with(csrf()))
                .andExpect(status().is(413))
                .andExpect(jsonPath("$.errorCode").value("WARRANTY_IMAGE_TOO_LARGE"))
                .andExpect(jsonPath("$.detail").value("Kích thước ảnh minh họa tối đa 5 MB."));
    }
}
