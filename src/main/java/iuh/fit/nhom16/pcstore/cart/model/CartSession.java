package iuh.fit.nhom16.pcstore.cart.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

// luu tru trang thai gio hang trong qua trinh xu ly nghiep vu
public final class CartSession implements Serializable {

    public static final String ATTRIBUTE = CartSession.class.getName();
    private static final int MAX_TRACKED_OPERATIONS = 200;

    // luu thao tac da thuc hien
    public record AppliedAddOperation(
            UUID operationId,
            UUID productId,
            int quantity) implements Serializable {
        public AppliedAddOperation {
            Objects.requireNonNull(operationId, "operationId");
            Objects.requireNonNull(productId, "productId");
        }
    }

    private long version;
    private final UUID mergeId;
    private final Map<UUID, Integer> quantities = new LinkedHashMap<>();
    private final Map<UUID, List<UUID>> packs = new LinkedHashMap<>();
    private final Map<UUID, AppliedAddOperation> appliedAdds = new LinkedHashMap<>();
    private final List<AppliedAddOperation> pendingAppliedAdds = new ArrayList<>();

    public CartSession() {
        this(UUID.randomUUID(), 0, Map.of());
    }

    public CartSession(UUID mergeId, long version, Map<UUID, Integer> quantities) {
        this.mergeId = mergeId;
        this.version = version;
        this.quantities.putAll(quantities);
    }

    public UUID mergeId() {
        return mergeId;
    }

    public CartSession copy() {
        CartSession copy = new CartSession(mergeId, version, quantities);
        copy.packs.putAll(packs);
        copy.appliedAdds.putAll(appliedAdds);
        return copy;
    }

    public AppliedAddOperation appliedAdd(UUID operationId) {
        return operationId == null ? null : appliedAdds.get(operationId);
    }

    public void preloadAppliedAdd(AppliedAddOperation operation) {
        if (operation != null) {
            putBoundedOperation(operation);
        }
    }

    public void recordAppliedAdd(AppliedAddOperation operation) {
        Objects.requireNonNull(operation, "operation");
        if (!appliedAdds.containsKey(operation.operationId())) {
            putBoundedOperation(operation);
            pendingAppliedAdds.add(operation);
        }
    }

    private void putBoundedOperation(AppliedAddOperation operation) {
        appliedAdds.put(operation.operationId(), operation);
        while (appliedAdds.size() > MAX_TRACKED_OPERATIONS) {
            UUID oldest = appliedAdds.keySet().iterator().next();
            appliedAdds.remove(oldest);
        }
    }

    public Map<UUID, AppliedAddOperation> appliedAdds() {

        return Collections.unmodifiableMap(appliedAdds);
    }

    public List<AppliedAddOperation> pendingAppliedAdds() {

        return Collections.unmodifiableList(pendingAppliedAdds);
    }

    public void clearPendingAppliedAdds() {

        pendingAppliedAdds.clear();
    }

    public long version() {
        return version;
    }

    public void incrementVersion() {
        version++;
    }

    public Map<UUID, Integer> quantities() {
        return quantities;
    }

    public Map<UUID, List<UUID>> packs() {
        return packs;
    }

    public Map<UUID, Integer> componentQuantities() {
        Map<UUID, Integer> totals = new LinkedHashMap<>(quantities);
        packs.values().forEach(ids -> ids.forEach(id -> totals.merge(id, 1, Integer::sum)));
        return totals;
    }
}
