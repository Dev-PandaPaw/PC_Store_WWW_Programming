package iuh.fit.nhom16.pcstore.aftersales.application;

import iuh.fit.nhom16.pcstore.aftersales.domain.WarrantyServiceMethod;
import iuh.fit.nhom16.pcstore.aftersales.domain.WarrantyStatus;

import java.time.Instant;
import java.util.UUID;

public record WarrantyNotification(
        UUID requestId,
        String requestCode,
        String email,
        String customerName,
        String orderCode,
        String productName,
        int quantity,
        WarrantyServiceMethod serviceMethod,
        WarrantyStatus status,
        String notes,
        String resolutionNotes,
        Instant warrantyExpiresAt
) { }
