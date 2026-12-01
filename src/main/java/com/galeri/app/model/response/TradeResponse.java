package com.galeri.app.model.response;

import com.galeri.app.model.enums.VehicleStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Takas (V40). differenceCents = verdiklerimiz - aldiklarimiz: arti ise kisi bize oder, eksi ise biz kisiye oderiz.
 * Fark planinin taksitleri araclarin odeme planlarinda (verilen aracin satis plani ya da gelen aracin alis plani).
 */
public record TradeResponse(
        UUID id,
        LocalDate tradeDate,
        ContactSummary contact,
        StaffSummary handledBy,
        String description,
        List<Item> outgoing,
        List<Item> incoming,
        long outgoingCents,
        long incomingCents,
        long differenceCents
) {
    public record Item(UUID vehicleId, String plate, String make, String model, Short modelYear, VehicleStatus status, long valueCents) {}
}
