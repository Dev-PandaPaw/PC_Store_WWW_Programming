package iuh.fit.nhom16.pcstore.aftersales.infrastructure;

import iuh.fit.nhom16.pcstore.aftersales.domain.WarrantyEntities.WarrantyRequestEntity;
import iuh.fit.nhom16.pcstore.aftersales.domain.WarrantyStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WarrantyRequestRepository extends JpaRepository<WarrantyRequestEntity, UUID> {

    List<WarrantyRequestEntity> findByCustomerIdOrderByCreatedAtDesc(UUID customerId);

    Optional<WarrantyRequestEntity> findByIdAndCustomerId(UUID id, UUID customerId);

    Optional<WarrantyRequestEntity> findByRequestCodeIgnoreCaseAndCustomerId(String requestCode, UUID customerId);

    List<WarrantyRequestEntity> findByOrderIdIn(Collection<UUID> orderIds);

    List<WarrantyRequestEntity> findByOrderIdAndProductId(UUID orderId, UUID productId);

    @Query("""
            select w from WarrantyRequest w
            where (:status is null or w.status = :status)
              and (:query is null or :query = ''
                   or lower(w.requestCode) like lower(concat('%', :query, '%'))
                   or lower(w.orderCodeSnapshot) like lower(concat('%', :query, '%'))
                   or (:shortPrefix is not null and upper(w.orderCodeSnapshot) like :shortPrefix and upper(w.orderCodeSnapshot) like :shortSuffix)
                   or lower(w.productNameSnapshot) like lower(concat('%', :query, '%'))
                   or lower(w.productSkuSnapshot) like lower(concat('%', :query, '%'))
                   or lower(w.contactName) like lower(concat('%', :query, '%'))
                   or lower(w.contactPhone) like lower(concat('%', :query, '%'))
                   or (w.serialNumber is not null and lower(w.serialNumber) like lower(concat('%', :query, '%'))))
            order by w.createdAt desc, w.id
            """)
    List<WarrantyRequestEntity> searchForAdmin(
            @Param("status") WarrantyStatus status,
            @Param("query") String query,
            @Param("shortPrefix") String shortPrefix,
            @Param("shortSuffix") String shortSuffix,
            Pageable pageable);
}
