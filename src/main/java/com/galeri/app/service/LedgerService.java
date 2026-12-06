package com.galeri.app.service;

import com.galeri.app.model.entity.Contact;
import com.galeri.app.model.entity.LedgerEntry;
import com.galeri.app.model.entity.Vehicle;
import com.galeri.app.model.enums.ExpenseRoot;
import com.galeri.app.model.enums.PlanDirection;
import com.galeri.app.model.request.AccountRequest;
import com.galeri.app.model.request.CapitalRequests;
import com.galeri.app.model.request.ContactPaymentRequest;
import com.galeri.app.model.request.ExpenseRequest;
import com.galeri.app.model.response.AccountResponse;
import com.galeri.app.model.response.CategoryResponse;
import com.galeri.app.model.response.LedgerEntryResponse;
import com.galeri.app.model.response.PocketExpenseResponse;
import com.galeri.app.model.response.VehicleCost;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

// Para defteri (bkz. docs/MIMARI.md §3). Sadece ADMIN.
public interface LedgerService {

    /** Kasa ve banka hesaplari, bakiyeleriyle. Kasa yoksa olusturulur. */
    List<AccountResponse> moneyAccounts();

    AccountResponse addBank(AccountRequest request);

    /** Banka hesabinin adini degistirir (gecmis hareketler ayni hesapta kalir, yeni ad gorunur). */
    AccountResponse renameBank(java.util.UUID accountId, AccountRequest request);

    /**
     * Banka hesabini kaldirir: hic hareketi yoksa silinir; varsa bakiyesi 0 olmali, arsivlenir (secim listelerinden kalkar,
     * gecmis hareketlerde adi gorunur). Kasa kaldirilamaz.
     */
    void removeBank(java.util.UUID accountId);

    /** accountId null ise galerinin tum hareketleri; yeniden eskiye. */
    List<LedgerEntryResponse> entries(UUID accountId);

    /** Donem karindaki "Diger kazanclar"in hareketleri: tarih, kategori, aciklama, hangi hesaba girdigi (duzeltmeler isaretli). */
    List<LedgerEntryResponse> otherIncomeEntries(LocalDate from, LocalDate to);

    /** Donemdeki masraflar (arac masrafi ve genel gider), duzeltmeleriyle; yeni once. */
    List<LedgerEntryResponse> expenses(java.time.LocalDate from, java.time.LocalDate to);

    /** Diger kazanc: INCOME -> secilen kasa / banka (yonetici). */
    LedgerEntryResponse addIncome(com.galeri.app.model.request.IncomeRequest request);

    LedgerEntryResponse addExpense(ExpenseRequest request);

    /** Toplu masraf: hepsi tek transaction'da, sirayla; biri hataliysa hicbiri yazilmaz. */
    List<LedgerEntryResponse> addExpenses(List<ExpenseRequest> requests);

    /** Masrafi duzenle: eski kayit terslenir, yeni degerlerle yeni kayit yazilir (tek transaction). */
    LedgerEntryResponse updateExpense(UUID entryId, ExpenseRequest request);

    /** Masrafi sil: ters kayit yazilir, para kasaya / bankaya geri doner. Ayni masraf iki kez silinemez. */
    LedgerEntryResponse deleteExpense(UUID entryId);

    /** Ayni tutarda ters yonde hareket atar; asil hareket silinmez. */
    LedgerEntryResponse correct(UUID entryId);

    List<CategoryResponse> categories(ExpenseRoot root);

    VehicleCost vehicleCost(UUID vehicleId);

    /** Konsinye araca cepten yapilan masraflar (V26; sadece takip, deftere yazilmaz). */
    List<PocketExpenseResponse> pocketExpenses(UUID vehicleId);

    /** Cepten masraf ekler: sadece konsinye arac (1062); hicbir hesaba, kara ya da sermayeye etkisi yok. */
    PocketExpenseResponse addPocketExpense(ExpenseRequest request);

    /** Cepten masrafin araci (yetki kontrolu icin); bu galerinin degilse 404. */
    UUID pocketExpenseVehicleId(UUID id);

    /** Cepten masrafi siler (defter kaydi olmadigi icin dogrudan). Silinen kaydin aracini doner. */
    UUID deletePocketExpense(UUID id);

    /**
     * Aracin pesin alis hareketini aracin alis bilgisine esitler (VehicleService cagirir, ayni transaction).
     * Tutar, tarih ya da hesap degistiyse eski hareket ters hareketle duzeltilir ve yenisi yazilir.
     */
    void syncVehiclePurchase(Vehicle vehicle, UUID purchaseAccountId);

    /**
     * Dukkan sahibinin cebinden odedigi kismi (vehicle.purchasePocketCents) VEHICLE_PURCHASE CAPITAL(sahibi) -> VEHICLE olarak
     * esitler: tutar, tarih ya da kisi degistiyse eskisi terslenir, yenisi yazilir; 0 ise varsa terslenir.
     */
    void syncPocketPurchase(Vehicle vehicle, UUID capitalAccountId);

    /** Cepten kismin yazildigi sermaye hesabi (yoksa null). */
    UUID pocketCapitalAccountId(Vehicle vehicle);

    /** Aracin gecerli alis hareketinin kaynak hesabi; yoksa null. */
    UUID purchaseAccountId(UUID vehicleId);

    // ------------------------------------------------------------------ odeme plani (PaymentPlanService cagirir)

    /**
     * Takasla kapanan taksit (V40): satista BALANCE(kisi) -> TRADE (tahsilat), alista TRADE -> BALANCE(kisi) (odeme).
     * Takasin iki tarafi ayni tutarda yazildigi icin ara hesabin bakiyesi 0 kalir.
     */
    LedgerEntry writeTradeSettlement(com.galeri.app.model.enums.PlanDirection direction, Vehicle vehicle, Contact contact,
                                     long amountCents, LocalDate date, String description);

    /** Satis: INCOME -> BALANCE(odeyen). Odeyenin carisi yoksa acilir. */
    LedgerEntry writeSale(Vehicle vehicle, Contact payer, long amountCents, LocalDate date);

    /** Panel kullanicisina satis: bedel taksitsiz, dogrudan INCOME -> kasa / banka (tahsil edilmis sayilir). */
    LedgerEntry writeDirectSale(Vehicle vehicle, UUID accountId, long amountCents, LocalDate date, String description);

    /** Sermaye hareketinin ozeti: gecerli mi, kimin sermayesi, tutar, tarih, karsi kasa / banka. */
    record CapitalEntryInfo(boolean active, UUID userId, long amountCents, LocalDate date, UUID moneyAccountId) {}

    java.util.Optional<CapitalEntryInfo> capitalEntryInfo(UUID entryId);

    /** Hareket hala gecerliyse (duzeltilmemis) tersini yazar; zaten duzeltildiyse bir sey yapmaz. */
    void reverseIfActive(UUID entryId);

    /**
     * Gecmis senet / cek aktarimi: plan toplami cariye acilis hareketiyle (OPENING_BALANCE) yazilir.
     * SALE: OPENING -> BALANCE(kisi) (bize borclu), PURCHASE: BALANCE(kisi) -> OPENING (biz borcluyuz).
     */
    LedgerEntry writeOpenItems(Contact contact, PlanDirection direction, long amountCents, LocalDate date);

    /**
     * Sermayedara ait gecmis evrak tahsil edildi: sermaye hesabi -> acilis hesabi (sermayesi artar). Kisinin acik sermaye
     * hesabi yoksa (ortakliktan cikmis) yazilmaz, null doner.
     */
    LedgerEntry creditHolder(UUID holderUserId, UUID tenantId, long amountCents, LocalDate date, String description);

    /** Sermayedarin nakit aldigi pay: kasa / banka -> CAPITAL(kullanici) (sermaye cekisi), araca bagli. */
    LedgerEntry withdrawToUser(UUID userId, UUID tenantId, UUID moneyAccountId, long amountCents, LocalDate date, Vehicle vehicle,
                               String description);

    /** Galerinin kasasi (yoksa acilir): sermayedarin islemlerinde para buraya girer / buradan cikar. */
    UUID cashAccountId();

    /** Ciro hareketleri: cekin / senedin alindigi kisiden portfoye (tahsilat), portfoyden verildigi kisiye (odeme). */
    record Endorsement(LedgerEntry in, LedgerEntry out) {}

    /**
     * Ciro: COLLECTION BALANCE(from) -> PORTFOLIO ve PAYMENT PORTFOLIO -> BALANCE(to), ayni tutar ve tarihle. Portfoy bakiyesi
     * 0'a doner. fromVehicle cekin geldigi satis, toVehicle (bos olabilir) cekle odenen alis.
     */
    Endorsement writeEndorsement(Vehicle fromVehicle, Contact from, Vehicle toVehicle, Contact to, long amountCents, LocalDate date,
                                 String inDescription, String outDescription);

    /**
     * Taksit kapanisi. SALE: tahsilat (COLLECTION) BALANCE(odeyen) -> kasa/banka;
     * PURCHASE: odeme (PAYMENT) kasa/banka -> BALANCE(odeyen). accountId kasa ya da banka olmali.
     */
    LedgerEntry writeSettlement(PlanDirection direction, Vehicle vehicle, Contact payer, UUID accountId,
                                long amountCents, LocalDate date, String description);

    /** Hareketi ters hareketle duzeltir (bagli kayit kontrolu yapmadan; plan islemleri icin). */
    void reverse(UUID entryId);

    /** Hareketi tersler ve olusan ters kaydi dondurur. */
    LedgerEntry reverseAndGet(UUID entryId);

    /** Aracin duzeltilmemis tum satis hareketlerini terser (satisi geri al). */
    void reverseVehicleSales(UUID vehicleId);

    /** Planli alis: BALANCE(odenecek kisi) -> VEHICLE. Odenecek kisinin carisi yoksa acilir. */
    LedgerEntry writePlannedPurchase(Vehicle vehicle, Contact payee, long amountCents, LocalDate date);

    /** Aracin gecerli (duzeltilmemis) tum alis hareketlerini terser: pesin ya da planli. */
    void reverseVehiclePurchases(UUID vehicleId);

    /** Aracin gecerli (duzeltilmemis) butun hareketlerini terser: alis, odemeler, masraflar, ortak katkilari (arac kaldirma). */
    void reverseVehicleEntries(UUID vehicleId);

    /** Aracin gecerli alis hareketleri (duzeltme ve duzeltilmis olanlar haric). */
    List<LedgerEntry> activeVehiclePurchases(UUID vehicleId);

    // ------------------------------------------------------------------ konsinye

    /**
     * Konsinye satista sahibine borc yazilmaz: komisyonu dogrular (1034), tahsil edilen kisim sahibinin sermayesine
     * CoOwnershipService.resyncProfitShares ile yazilir. Satis, satisi geri alma ve arac guncellemesi cagirir.
     */
    void syncConsignmentSettlement(Vehicle vehicle);

    /** Kullaniciya (konsinye sahibi) odeme: kasa / banka -> kullanicinin carisi. */
    LedgerEntryResponse payUser(UUID userId, ContactPaymentRequest request);

    /** Kisiye odeme (ornegin konsinye sahibine): PAYMENT kasa/banka -> BALANCE(kisi). Kismi olabilir. */
    LedgerEntryResponse payContact(UUID contactId, ContactPaymentRequest request);

    // ------------------------------------------------------------------ kasa islemleri

    /** Virman: TRANSFER kasa/banka -> kasa/banka; toplam nakit degismez. */
    LedgerEntryResponse transfer(CapitalRequests.Transfer request);

    /**
     * Acilis bakiyesi (sisteme geciste): OPENING -> kasa/banka; caride OPENING -> BALANCE (kisi bize borclu) ya da
     * BALANCE -> OPENING (biz borcluyuz). Hesap basina bir kez; duzeltilirse (Kasa'dan) yeniden girilebilir.
     */
    LedgerEntryResponse openingBalance(CapitalRequests.Opening request);
}
