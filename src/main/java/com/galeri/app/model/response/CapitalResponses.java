package com.galeri.app.model.response;

import com.galeri.app.model.enums.CapitalBase;
import com.galeri.app.model.enums.Ownership;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

// Sermaye ve donem kari cevaplari (sadece ADMIN). Tutarlar kurus, paylar baz puan (10000 = %100).
public final class CapitalResponses {

    private CapitalResponses() {}

    /**
     * Ortak: sermayesi CAPITAL hesabinin bakiyesinden hesaplanir, hicbir yerde saklanmaz. Sermaye = nakitteki + araclarda
     * bagli (stoktaki ortak araclardaki odenmis katkilari). Pay toplam sermayeden; cekis en fazla nakitteki kadar.
     */
    public record Partner(UUID userId, String name, String phone, boolean owner, long capitalCents,
                          long cashCents, long boundCents, int shareBp) {}

    /**
     * Donemde satilan arac. profitCents aracin kari (konsinyede komisyon); poolProfitCents havuza kalan kisim:
     * galeri aracinda kar, konsinyede komisyon, ortak aracta havuzun payi + dukkan payi (ortaklarin payi dusulmus).
     */
    public record SoldVehicle(VehicleRef vehicle, Ownership ownership, LocalDate saleDate, long salePriceCents,
                              Long costCents, long profitCents, long poolProfitCents) {}

    /**
     * Ortagin bu donemdeki payi: capitalCents agirligi = donem sonu nakitteki sermayesi (araclarda bagli kismi ve bu
     * donemin karindan eklenen haric); onerilen = net kar x pay; allocated = donem icinde sermayeye eklenmis olan.
     */
    public record PartnerProfit(UUID userId, String name, boolean owner, long capitalCents, int shareBp,
                                long suggestedCents, long allocatedCents) {}

    /**
     * Havuzun donem kari = galeri araclarinin kari + ortak araclarda havuzun payi (dukkan payi dahil) + komisyonlar
     * - genel giderler (MIMARI §5). coOwnedProfitCents ortak araclarda ortaklara yazilan kar paylari: satista dogrudan
     * sermayelerine gecer, nete girmez (bilgi). Paylar donem sonundaki nakitteki sermayelerden.
     */
    /**
     * otherIncomeCents: araca bagli olmayan diger kazanclar (giris tarihine gore); araca bagli olanlar aracin karinda
     * (vehicleProfitCents ve satir karinda). net = vehicleProfit + commission + otherIncome - generalExpense.
     */
    public record PeriodProfit(LocalDate from, LocalDate to, List<SoldVehicle> vehicles,
                               long vehicleProfitCents, long commissionCents, long generalExpenseCents, long netCents,
                               long coOwnedProfitCents, List<PartnerProfit> partners,
                               long otherIncomeCents, List<IncomeLine> otherIncomes, List<PersonProfit> people) {}

    /**
     * Donemin kari kisi kisi: dukkan sahibine galerinin net kari (araclar, ortak araclarda havuz ve dukkan payi, komisyon,
     * diger kazanclar - genel giderler), ortaklara donemde satilan ortak araclardaki kar paylari (satis gunune gore).
     * vehicles: kisinin kar aldigi araclar ve o aractaki payi (dukkan sahibinde aracin havuz payi).
     */
    public record PersonProfit(UUID userId, String name, boolean owner, long profitCents, List<PersonVehicle> vehicles) {}

    public record PersonVehicle(VehicleRef vehicle, LocalDate saleDate, long profitCents) {}

    /** Diger kazanc kategori toplami; category bos = kategorisiz. */
    public record IncomeLine(String category, long amountCents) {}

    /**
     * Sermayedar gorunumu (V16 dukkan sahibi modeli). Havuz: kasa + bankalar + araclar + alacaklar - borclar. Sermayedarin
     * sermayesi defterden (girisler, cekisler, aktarimlar, arac kar paylari); dukkan sahibininki havuzdan sermayedarlar
     * cikinca kalan. Sermayedarda vehicleCents araclardaki odenmis katkidir; dukkan sahibinde diger sermayedarlarin
     * katkisi dusulmus stok net degeridir (arac masraflari dahil). otherCents gercek alacak / borctur. shareBp sadece bilgi.
     */
    public record Holder(UUID userId, String name, boolean owner, CapitalBase base, long capitalCents, long cashCents,
                         long vehicleCents, long otherCents, int shareBp, List<HolderVehicle> vehicles, long balanceCents) {}

    public record HolderVehicle(VehicleRef vehicle, long cents) {}
}
