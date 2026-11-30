package iuh.fit.nhom16.pcstore.configuration.persistence;

import org.springframework.boot.mongodb.autoconfigure.MongoClientSettingsBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.TimeUnit;

@Configuration
public class MongoPersistenceConfig {

    @Bean
    public MongoClientSettingsBuilderCustomizer mongoClientTimeoutCustomizer() {
        return builder -> builder
                .applyToClusterSettings(cluster -> cluster.serverSelectionTimeout(4, TimeUnit.SECONDS))
                .applyToSocketSettings(socket -> socket
                        .connectTimeout(4, TimeUnit.SECONDS)
                        .readTimeout(8, TimeUnit.SECONDS));
    }
}

