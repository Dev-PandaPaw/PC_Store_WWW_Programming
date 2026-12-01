package iuh.fit.nhom16.pcstore.aftersales.infrastructure;

import iuh.fit.nhom16.pcstore.aftersales.domain.WarrantyEntities.WarrantyImageEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface WarrantyImageRepository extends JpaRepository<WarrantyImageEntity, UUID> {

    List<WarrantyImageEntity> findByWarrantyRequestIdOrderByCreatedAtAsc(UUID warrantyRequestId);
}
