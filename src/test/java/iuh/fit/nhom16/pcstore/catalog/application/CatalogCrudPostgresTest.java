package iuh.fit.nhom16.pcstore.catalog.application;

import iuh.fit.nhom16.pcstore.ai.AiGateway;
import iuh.fit.nhom16.pcstore.catalog.api.dto.ProductRequest;
import iuh.fit.nhom16.pcstore.catalog.api.dto.ProductSpecRequest;
import iuh.fit.nhom16.pcstore.catalog.domain.Category;
import iuh.fit.nhom16.pcstore.catalog.domain.Product;
import iuh.fit.nhom16.pcstore.catalog.domain.ProductSpec;
import iuh.fit.nhom16.pcstore.catalog.infrastructure.persistence.CategoryRepository;
import iuh.fit.nhom16.pcstore.catalog.infrastructure.persistence.ProductRepository;
import iuh.fit.nhom16.pcstore.catalog.infrastructure.persistence.StorefrontCatalogRepository;
import iuh.fit.nhom16.pcstore.catalog.infrastructure.persistence.StorefrontDataRepository;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.Properties;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

@EnabledIfSystemProperty(named = "catalog.postgres", matches = "true")
class CatalogCrudPostgresTest {
    @Test
    void publishesNewProductsWithCurrentPricesAndHidesInactiveProducts() throws Exception {
        Properties settings = new Properties();
        if (Files.exists(Path.of(".env"))) {
            try (var reader = Files.newBufferedReader(Path.of(".env"))) {
                settings.load(reader);
            }
        }

        try (var connection = DriverManager.getConnection(
                    setting(settings, "DB_URL"),
                    setting(settings, "DB_USERNAME"),
                    setting(settings, "DB_PASSWORD"));
             var factory = new Configuration()
                     .addAnnotatedClass(Product.class)
                     .addAnnotatedClass(ProductSpec.class)
                     .addAnnotatedClass(Category.class)
                     .setProperty("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect")
                     .setProperty("hibernate.boot.allow_jdbc_metadata_access", "false")
                     .buildSessionFactory();
             var session = factory.withOptions().connection(connection).openSession()) {
            var transaction = session.beginTransaction();
            try {
                createTemporaryTables(connection);

                var repositories = new JpaRepositoryFactory(session);
                var categories = repositories.getRepository(CategoryRepository.class);
                var products = repositories.getRepository(ProductRepository.class);
                var storefront = repositories.getRepository(StorefrontDataRepository.class);
                var catalog = new CatalogService(products, categories);
                var search = new SmartSearchService(new StorefrontCatalogRepository(storefront, new JsonMapper()),
                        mock(AiGateway.class));

                var category = new Category();
                category.setSlug("storage");
                category.setName("Ổ cứng SSD");
                UUID categoryId = categories.save(category).getId();
                UUID productId = catalog.createProduct(request(categoryId, 2_490_000)).getId();
                session.flush();
                session.clear();

                assertEquals(2_490_000, search.search("PixelCore", "storage", "featured", false, "test")
                        .products().getFirst().price());
                assertTrue(storefront.findStorefrontCategoriesJson().contains("storage"));
                assertTrue(storefront.findStorefrontProductsJson(null, null, null, null, null, false, "featured")
                        .contains("2000 GB"));

                catalog.updateProduct(productId, request(categoryId, 2_190_000));
                session.flush();
                session.clear();
                assertEquals(2_190_000, search.search("PixelCore", "storage", "featured", false, "test")
                        .products().getFirst().price());

                catalog.updateProductStatus(productId, "INACTIVE");
                session.flush();
                session.clear();
                assertTrue(search.search("PixelCore", "storage", "featured", false, "test").products().isEmpty());
                assertTrue(catalog.getProductById(productId).isEmpty());
                assertTrue(catalog.getProductBySlug("test-pixelcore-ssd").isEmpty());
                assertTrue(catalog.getAllProductsForAdmin().stream().anyMatch(product -> product.getId().equals(productId)));
            } finally {
                transaction.rollback();
            }
        }
    }

    private static ProductRequest request(UUID categoryId, long price) {
        return new ProductRequest(categoryId, "TEST-SSD-PIXELCORE", "test-pixelcore-ssd", "SSD PixelCore",
                "PixelCore", null, BigDecimal.valueOf(price), 12, null,
                new ProductSpecRequest(null, null, null, 2000, "NVMe", null, null, null, null));
    }

    private static void createTemporaryTables(Connection connection) throws Exception {
        var schema = new String(CatalogCrudPostgresTest.class
                .getResourceAsStream("/db/order-demo/V1__uuid_demo_schema.sql").readAllBytes(),
                java.nio.charset.StandardCharsets.UTF_8);
        try (var statement = connection.createStatement()) {
            statement.execute(schema.replace("CREATE TABLE ", "CREATE TEMP TABLE "));
        }
    }

    private static String setting(Properties settings, String name) {
        return System.getenv().getOrDefault(name, settings.getProperty(name, ""));
    }
}
