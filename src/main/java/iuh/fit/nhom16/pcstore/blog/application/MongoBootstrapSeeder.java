package iuh.fit.nhom16.pcstore.blog.application;

import iuh.fit.nhom16.pcstore.tracking.mongo.MongoActivityLogSyncService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class MongoBootstrapSeeder {

    private static final Logger log = LoggerFactory.getLogger(MongoBootstrapSeeder.class);

    private final BlogService blogService;
    private final MongoActivityLogSyncService activityLogSyncService;
    private final boolean seedOnStartup;

    public MongoBootstrapSeeder(
            BlogService blogService,
            MongoActivityLogSyncService activityLogSyncService,
            @Value("${app.mongodb.seed-on-startup:false}") boolean seedOnStartup) {
        this.blogService = blogService;
        this.activityLogSyncService = activityLogSyncService;
        this.seedOnStartup = seedOnStartup;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        if (!seedOnStartup) {
            return;
        }
        try {
            int seededArticles = blogService.seedOnStartupIfEmpty();
            int migratedLogs = activityLogSyncService.migrateRecentFromPostgres(500);
            Map<String, Object> overview = blogService.getMongoOverview();
            log.info(
                    "MongoDB Polyglot Persistence ready: seededArticles={}, migratedLogs={}, overview={}",
                    seededArticles,
                    migratedLogs,
                    overview
            );
        } catch (Exception ex) {
            log.warn("MongoDB startup sync skipped (PostgreSQL fallback remains active): {}", ex.getMessage());
        }
    }
}

