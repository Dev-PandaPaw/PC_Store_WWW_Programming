package iuh.fit.nhom16.pcstore.aftersales.infrastructure;

import iuh.fit.nhom16.pcstore.aftersales.domain.WarrantyEntities.WarrantyEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface WarrantyEventRepository extends JpaRepository<WarrantyEventEntity, Long> {

    List<WarrantyEventEntity> findByWarrantyRequestIdOrderByIdAsc(UUID warrantyRequestId);
}
