package iuh.fit.nhom16.pcstore.tracking.mongo;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;

public interface UserActivityLogMongoRepository extends MongoRepository<UserActivityLogDocument, String> {

    boolean existsByPostgresLogId(String postgresLogId);

    List<UserActivityLogDocument> findByPostgresLogIdIn(Collection<String> postgresLogIds);

    List<UserActivityLogDocument> findTop30ByOrderByCreatedAtDesc();
}
