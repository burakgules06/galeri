package com.galeri.app.model.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Takas (V40): ayni kisiyle ayni gun stoktan arac(lar) verip arac(lar) almak.
 * <ul>
 *   <li>outgoing: verdigimiz stok araclari ve takas degerleri (satis bedeli).</li>
 *   <li>incoming: aldigimiz araclar, arac formundaki bilgilerle. Takas degeri {@code actualPurchaseCents}; satici, alis tarihi,
 *       alan calisan ve odeme plani takastan gelir (istekteki degerleri yok sayilir). Konsinye olamaz.</li>
 *   <li>difference: verdiklerimizin toplami ile aldiklarimizinki arasindaki fark. Toplami farka esit olmali, fark yoksa bos.
 *       Fark bizdeyse (verdiklerimiz fazla) kisi oder, satis planinda; karsidaysa biz oderiz, gelen aracin alis planinda.</li>
 * </ul>
 */
public record TradeRequest(
        @NotNull LocalDate tradeDate,
        @NotNull UUID contactId,
        UUID handledById,
        @NotEmpty @Size(max = 10) List<@Valid Outgoing> outgoing,
        @NotEmpty @Size(max = 10) List<@Valid VehicleRequest> incoming,
        @Size(max = 60) List<@Valid InstallmentRequest> difference,
        @Size(max = 500) String description
) {
    public record Outgoing(@NotNull UUID vehicleId, @NotNull @Positive Long valueCents) {}
}
