package com.galeri.app.service.impl;

import com.galeri.app.model.entity.Account;
import com.galeri.app.model.entity.Contact;
import com.galeri.app.model.entity.PanelUser;
import com.galeri.app.model.entity.Vehicle;
import com.galeri.app.model.enums.AccountType;
import com.galeri.app.model.enums.InstallmentStatus;
import com.galeri.app.model.enums.LedgerEntryType;
import com.galeri.app.model.enums.Ownership;
import com.galeri.app.model.enums.PaymentMethod;
import com.galeri.app.model.enums.PlanDirection;
import com.galeri.app.model.enums.VehicleStatus;
import com.galeri.app.model.response.CapitalResponses.PeriodProfit;
import com.galeri.app.model.response.DashboardResponse.MonthStat;
import com.galeri.app.model.response.DashboardResponse.PartnerShare;
import com.galeri.app.model.response.DashboardResponse;
import com.galeri.app.model.response.InstallmentResponse;
import com.galeri.app.repository.AccountRepository;
import com.galeri.app.repository.ContactRepository;
import com.galeri.app.repository.LedgerEntryRepository;
import com.galeri.app.repository.VehicleRepository;
import com.galeri.app.service.CapitalService;
import com.galeri.app.service.PaymentPlanService;
import com.galeri.app.support.TestSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DashboardServiceImplTest {

    @Mock private AccountRepository accountRepository;
    @Mock private LedgerEntryRepository entryRepository;
    @Mock private ContactRepository contactRepository;
    @Mock private com.galeri.app.repository.PanelUserRepository panelUserRepository;
    @Mock private VehicleRepository vehicleRepository;
    @Mock private PaymentPlanService paymentPlanService;
    @Mock private CapitalService capitalService;

    // "Su an": 1 Temmuz 2026, Istanbul
    private final Clock clock = Clock.fixed(Instant.parse("2026-07-01T06:00:00Z"), ZoneOffset.UTC);
    private final UUID tenantId = UUID.randomUUID();
    private DashboardServiceImpl service;

    private final PanelUser owner = user("Furkan Kaya", "ADMIN");
    private final PanelUser partner = user("Selin Arslan", "INVESTOR");
    private final Contact buyer = contact("Ayse Demir", false);
    private final Contact seller = contact("Mehmet Yilmaz", false);

    private final Account cash = account(AccountType.CASH, null);
    private final Account ownerCapital = capital(owner);
    private final Account partnerCapital = capital(partner);
    private final Account buyerBalance = account(AccountType.BALANCE, buyer);
    private final Account sellerBalance = account(AccountType.BALANCE, seller);

    @BeforeEach
    void setUp() {
        service = new DashboardServiceImpl(accountRepository, entryRepository, contactRepository, panelUserRepository, vehicleRepository,
                paymentPlanService, capitalService, clock);
        when(paymentPlanService.list(null, null, null, null)).thenReturn(List.of());
        when(capitalService.periodProfit(any(), any())).thenReturn(profit(0, 0));
        TestSession.open(UUID.randomUUID(), tenantId, "ADMIN");

        when(accountRepository.findByTenantIdAndTypeInOrderByCreatedAtAsc(eq(tenantId), anyCollection()))
                .thenReturn(List.of(cash, ownerCapital, partnerCapital, buyerBalance, sellerBalance));
        when(contactRepository.findAllById(any())).thenReturn(List.of(buyer, seller));
        when(panelUserRepository.findAllById(any())).thenReturn(List.of(owner, partner));
        // giren: kasa 9.000, alici carisi 500; cikan: sahip 6.000, ortak 2.000 (+ ortak 1.000 sonradan), satici carisi 300
        when(entryRepository.incomingTotals(tenantId)).thenReturn(List.<Object[]>of(
                new Object[]{cash.getId(), 900000L}, new Object[]{buyerBalance.getId(), 50000L}));
        when(entryRepository.outgoingTotals(tenantId)).thenReturn(List.<Object[]>of(
                new Object[]{ownerCapital.getId(), 600000L}, new Object[]{partnerCapital.getId(), 300000L},
                new Object[]{sellerBalance.getId(), 30000L}));
        when(entryRepository.vehicleExpenseTotals(tenantId, LedgerEntryType.VEHICLE_EXPENSE, AccountType.VEHICLE)).thenReturn(List.of());
        when(vehicleRepository.findByTenantIdAndStatus(tenantId, VehicleStatus.IN_STOCK)).thenReturn(List.of());
        when(vehicleRepository.findByTenantIdAndPurchaseDateBetween(any(), any(), any())).thenReturn(List.of());
        when(vehicleRepository.findByTenantIdAndSaleDateBetween(any(), any(), any())).thenReturn(List.of());
    }

    @AfterEach
    void tearDown() {
        TestSession.close();
    }

    @Test
    void sermayePaylari_sahipIlkSirada_yuzdeBazPuanla() {
        DashboardResponse r = service.summary();

        assertThat(r.capitalCents()).isEqualTo(900000L);
        assertThat(r.partners()).extracting(PartnerShare::name).containsExactly("Furkan Kaya", "Selin Arslan");
        assertThat(r.partners().get(0).owner()).isTrue();
        assertThat(r.partners()).extracting(PartnerShare::shareBasisPoints).containsExactly(6667, 3333);
        assertThat(r.cashCents()).isEqualTo(900000L);
    }

    @Test
    void cariArtiAlacak_cariEksiVerecek() {
        DashboardResponse r = service.summary();

        assertThat(r.receivableCents()).isEqualTo(50000L);
        assertThat(r.receivables()).singleElement().satisfies(b -> assertThat(b.name()).isEqualTo("Ayse Demir"));
        assertThat(r.payableCents()).isEqualTo(30000L);
        assertThat(r.payables()).singleElement().satisfies(b -> assertThat(b.amountCents()).isEqualTo(30000L));
    }

    @Test
    void sonAltiAy_karDonemKariIleAyniTanim_ayinTamami() {
        Vehicle sold = new Vehicle();
        sold.setId(UUID.randomUUID());
        sold.setPurchaseDate(LocalDate.of(2026, 5, 2));
        sold.setSaleDate(LocalDate.of(2026, 6, 15));
        sold.setActualPurchaseCents(100000L);
        sold.setSalePriceCents(130000L);
        when(vehicleRepository.findByTenantIdAndPurchaseDateBetween(any(), any(), any())).thenReturn(List.of(sold));
        when(vehicleRepository.findByTenantIdAndSaleDateBetween(any(), any(), any())).thenReturn(List.of(sold));
        // Haziran: havuzun kari (galeri + ortak araclarda havuz payi + komisyon - genel gider) Donem karindan
        when(capitalService.periodProfit(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30)))
                .thenReturn(profit(25000L, 3900000L));

        List<MonthStat> months = service.summary().months();

        assertThat(months).hasSize(6);
        assertThat(months.get(0).month()).isEqualTo(2);
        MonthStat may = months.get(3), june = months.get(4);
        assertThat(may.bought()).isEqualTo(1);
        assertThat(may.profitCents()).isZero();
        assertThat(june.sold()).isEqualTo(1);
        assertThat(june.revenueCents()).isEqualTo(130000L);
        assertThat(june.profitCents()).isEqualTo(25000L);
        assertThat(june.commissionCents()).isEqualTo(3900000L);
    }

    private static PeriodProfit profit(long net, long commission) {
        return new PeriodProfit(null, null, List.of(), 0, commission, 0, net, 0, List.of(), 0, List.of(), List.of());
    }

    @Test
    void konsinyeArac_stokSayisinaVeMaliyetineGirmez_ayriSayilir() {
        Vehicle own = new Vehicle();
        own.setId(UUID.randomUUID());
        own.setPurchaseDate(LocalDate.of(2026, 6, 1));
        own.setActualPurchaseCents(100000L);
        Vehicle consigned = new Vehicle();
        consigned.setId(UUID.randomUUID());
        consigned.setPurchaseDate(LocalDate.of(2026, 3, 1));
        consigned.setOwnership(Ownership.CONSIGNMENT);
        when(vehicleRepository.findByTenantIdAndStatus(tenantId, VehicleStatus.IN_STOCK)).thenReturn(List.of(own, consigned));

        DashboardResponse r = service.summary();

        assertThat(r.inStockCount()).isEqualTo(1);
        assertThat(r.consignmentCount()).isEqualTo(1);
        assertThat(r.stockCostCents()).isEqualTo(100000L);
        assertThat(r.averageDaysInStock()).isEqualTo(30);   // sadece galerinin araci (1 Haziran -> 1 Temmuz)
    }

    @Test
    void gecikenTahsilatlar_veBuHaftaninTaksitleri_ayrilir() {
        // Bugun 1 Temmuz: gecikmis satis taksiti, bugunku tahsilat, 6 gun sonraki odeme, 7 gun sonraki (hafta disi), odenmis
        when(paymentPlanService.list(null, null, null, null)).thenReturn(List.of(
                installment(PlanDirection.SALE, LocalDate.of(2026, 6, 25), 1000L, InstallmentStatus.OVERDUE),
                installment(PlanDirection.SALE, LocalDate.of(2026, 7, 1), 2000L, InstallmentStatus.UPCOMING),
                installment(PlanDirection.PURCHASE, LocalDate.of(2026, 7, 7), 3000L, InstallmentStatus.UPCOMING),
                installment(PlanDirection.SALE, LocalDate.of(2026, 7, 8), 4000L, InstallmentStatus.UPCOMING),
                installment(PlanDirection.SALE, LocalDate.of(2026, 6, 20), 5000L, InstallmentStatus.PAID)));

        DashboardResponse r = service.summary();

        assertThat(r.overdueCount()).isEqualTo(1);
        assertThat(r.overdueCents()).isEqualTo(1000L);
        assertThat(r.week()).extracting(InstallmentResponse::amountCents).containsExactly(2000L, 3000L);
        assertThat(r.weekCollectCents()).isEqualTo(2000L);
        assertThat(r.weekPayCents()).isEqualTo(3000L);
    }

    private static InstallmentResponse installment(PlanDirection direction, LocalDate due, long amount, InstallmentStatus status) {
        return new InstallmentResponse(UUID.randomUUID(), UUID.randomUUID(), direction, null, 1, 1, due, amount,
                PaymentMethod.PROMISSORY_NOTE, null, null, null, status, 0, null, null);
    }

    private Contact contact(String name, boolean unused) {
        Contact c = new Contact();
        c.setId(UUID.randomUUID());
        c.setTenantId(tenantId);
        c.setName(name);
        return c;
    }

    private PanelUser user(String name, String role) {
        PanelUser u = new PanelUser();
        u.setId(UUID.randomUUID());
        u.setFullName(name);
        u.setRole(role);
        return u;
    }

    private Account capital(PanelUser u) {
        Account a = account(AccountType.CAPITAL, null);
        a.setName(u.getFullName());
        a.setUserId(u.getId());
        return a;
    }

    private Account account(AccountType type, Contact c) {
        Account a = new Account();
        a.setId(UUID.randomUUID());
        a.setTenantId(tenantId);
        a.setType(type);
        a.setName(c == null ? type.name() : c.getName());
        a.setContactId(c == null ? null : c.getId());
        return a;
    }
}
