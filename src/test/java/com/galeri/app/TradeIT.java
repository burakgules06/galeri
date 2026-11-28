package com.galeri.app;

import com.galeri.app.exception.runtime.ApplicationRuntimeException;
import com.galeri.app.model.enums.AccountType;
import com.galeri.app.model.enums.ContactType;
import com.galeri.app.model.enums.ContributionSource;
import com.galeri.app.model.enums.Fuel;
import com.galeri.app.model.enums.InstallmentStatus;
import com.galeri.app.model.enums.Ownership;
import com.galeri.app.model.enums.PaymentMethod;
import com.galeri.app.model.enums.PlanDirection;
import com.galeri.app.model.enums.Transmission;
import com.galeri.app.model.request.CapitalRequests;
import com.galeri.app.model.request.CollectRequest;
import com.galeri.app.model.request.ContactRequest;
import com.galeri.app.model.request.InstallmentRequest;
import com.galeri.app.model.request.ShareRequest;
import com.galeri.app.model.request.TradeRequest;
import com.galeri.app.model.request.VehicleRequest;
import com.galeri.app.model.request.VehicleSaleRequest;
import com.galeri.app.model.response.CapitalResponses;
import com.galeri.app.model.response.InstallmentResponse;
import com.galeri.app.model.response.PaymentPlanResponse;
import com.galeri.app.model.response.TradeResponse;
import com.galeri.app.service.CapitalService;
import com.galeri.app.service.ContactService;
import com.galeri.app.service.LedgerService;
import com.galeri.app.service.PaymentPlanService;
import com.galeri.app.service.TradeService;
import com.galeri.app.service.VehicleService;
import com.galeri.app.support.LedgerInvariants;
import com.galeri.app.support.TestSession;
import com.galeri.app.support.TestUsers;
import org.assertj.core.api.ThrowableAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Takas (V40) gercek Postgres'te: verilen araclar satilir, gelenler stoka girer, takasla kapanan kisim takas ara hesabindan
// gecer (bakiyesi 0), kisinin carisinde sadece fark kalir; takas butunuyle geri alinir.
@SpringBootTest
class TradeIT {

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock tradeClock() {
            return Clock.fixed(Instant.parse("2026-11-28T07:00:00Z"), ZoneOffset.UTC);
        }
    }

    private static final long TL = 100;

    @Autowired private JdbcTemplate jdbc;
    @Autowired private ContactService contactService;
    @Autowired private LedgerService ledgerService;
    @Autowired private CapitalService capitalService;
    @Autowired private com.galeri.app.service.CoOwnershipService coOwnershipService;
    @Autowired private VehicleService vehicleService;
    @Autowired private PaymentPlanService paymentPlanService;
    @Autowired private TradeService tradeService;

    private final LocalDate today = LocalDate.of(2026, 11, 28);
    private UUID tenant, owner, cash, ali, veli;
    private int plates;

    @BeforeEach
    void setUp() {
        tenant = UUID.randomUUID();
        owner = UUID.randomUUID();
        String suffix = Long.toString(ThreadLocalRandom.current().nextLong(1_000_000_000L, 9_999_999_999L));
        jdbc.update("insert into tenant (id, slug, display_name) values (?, ?, 'Takas')", tenant, "takas-" + suffix);
        jdbc.update("insert into panel_user (id, tenant_id, phone, password_hash, full_name, role) values (?, ?, ?, 'x', 'Test', 'ADMIN')",
                owner, tenant, "95" + suffix);
        TestSession.open(owner, tenant, "ADMIN");
        cash = ledgerService.moneyAccounts().stream().filter(a -> a.type() == AccountType.CASH).findFirst().orElseThrow().id();
        ali = contactService.create(new ContactRequest("Ali Takas", null, ContactType.PERSON, null)).id();
        veli = contactService.create(new ContactRequest("Veli Alıcı", null, ContactType.PERSON, null)).id();
        capitalService.move(owner, new CapitalRequests.Movement(CapitalRequests.Direction.IN, cash, today, 5_000_000 * TL, null));
        check("hazirlik");
    }

    @AfterEach
    void tearDown() {
        TestSession.close();
    }

    @Test
    void birVerBirAl_farkiKisiOder_defterTutarli_takasButunuyleGeriAlinir() {
        UUID audi = stock(500_000 * TL);
        TradeResponse t = trade(List.of(out(audi, 600_000 * TL)), List.of(incoming(400_000 * TL, Ownership.DEALER, null)),
                List.of(new InstallmentRequest(today, 200_000 * TL, PaymentMethod.CASH, null, null, true, cash)));
        UUID clio = t.incoming().get(0).vehicleId();

        assertThat(t.differenceCents()).isEqualTo(200_000 * TL);
        assertThat(status(audi)).isEqualTo("SOLD");
        assertThat(status(clio)).isEqualTo("IN_STOCK");
        assertThat(balance(ali)).as("kisinin carisinde fark kalmaz: pesin odendi").isZero();
        assertThat(tradeAccount()).as("takas ara hesabi").isZero();
        assertThat(accountBalance(cash)).as("kasa: 5.000.000 - 500.000 alis + 200.000 fark").isEqualTo(4_700_000 * TL);
        assertThat(capitalService.periodProfit(today.withDayOfMonth(1), today).vehicleProfitCents()).isEqualTo(100_000 * TL);
        assertThat(methods(audi, PlanDirection.SALE)).containsExactlyInAnyOrder("TRADE:40000000:PAID", "CASH:20000000:PAID");
        assertThat(methods(clio, PlanDirection.PURCHASE)).containsExactly("TRADE:40000000:PAID");
        assertThat(jdbc.queryForObject("select seller_id from vehicle where id = ?", UUID.class, clio)).isEqualTo(ali);
        assertThat(tradeService.list()).hasSize(1);
        check("takas");

        // Takasa bagli kayitlar tek basina degismez
        expectError(1073, () -> vehicleService.undoSale(audi));
        expectError(1073, () -> vehicleService.remove(clio));
        UUID tradeRow = plan(clio, PlanDirection.PURCHASE).installments().get(0).id();
        expectError(1073, () -> paymentPlanService.undo(tradeRow));

        tradeService.undo(t.id());
        assertThat(status(audi)).isEqualTo("IN_STOCK");
        assertThat(status(clio)).isEqualTo("REMOVED");
        assertThat(balance(ali)).isZero();
        assertThat(tradeAccount()).isZero();
        assertThat(accountBalance(cash)).isEqualTo(4_500_000 * TL);
        assertThat(tradeService.list()).isEmpty();
        check("geri alindi");

        // Ayni arac yeniden takasa verilebilir
        trade(List.of(out(audi, 600_000 * TL)), List.of(incoming(600_000 * TL, Ownership.DEALER, null)), List.of());
        check("yeniden");
    }

    @Test
    void ikiVerBirAl_farkiBizOderiz_senetli_sonradanOdemeVarsaGeriAlinmaz() {
        UUID a = stock(400_000 * TL);
        UUID b = stock(300_000 * TL);
        TradeResponse t = trade(List.of(out(a, 500_000 * TL), out(b, 400_000 * TL)),
                List.of(incoming(1_200_000 * TL, Ownership.DEALER, null)),
                List.of(new InstallmentRequest(today, 100_000 * TL, PaymentMethod.CASH, null, null, true, cash),
                        note(today.plusMonths(1), 100_000 * TL), note(today.plusMonths(2), 100_000 * TL)));
        UUID bmw = t.incoming().get(0).vehicleId();

        assertThat(t.differenceCents()).isEqualTo(-300_000 * TL);
        assertThat(plan(a, PlanDirection.SALE).basket()).as("iki arac tek satis planinda").hasSize(2);
        assertThat(methods(a, PlanDirection.SALE)).containsExactly("TRADE:90000000:PAID");
        assertThat(methods(bmw, PlanDirection.PURCHASE)).containsExactlyInAnyOrder("TRADE:90000000:PAID", "CASH:10000000:PAID",
                "PROMISSORY_NOTE:10000000:OPEN", "PROMISSORY_NOTE:10000000:OPEN");
        assertThat(balance(ali)).as("iki senet borcumuz").isEqualTo(-200_000 * TL);
        assertThat(tradeAccount()).isZero();
        assertThat(capitalService.periodProfit(today.withDayOfMonth(1), today).vehicleProfitCents()).isEqualTo(200_000 * TL);
        check("takas");

        InstallmentResponse firstNote = plan(bmw, PlanDirection.PURCHASE).installments().stream()
                .filter(i -> i.method() == PaymentMethod.PROMISSORY_NOTE).findFirst().orElseThrow();
        paymentPlanService.collect(firstNote.id(), new CollectRequest(cash, today));
        expectError(1074, () -> tradeService.undo(t.id()));
        paymentPlanService.undo(firstNote.id());

        tradeService.undo(t.id());
        assertThat(status(a)).isEqualTo("IN_STOCK");
        assertThat(status(b)).isEqualTo("IN_STOCK");
        assertThat(status(bmw)).isEqualTo("REMOVED");
        assertThat(balance(ali)).isZero();
        assertThat(paymentPlanService.list(null, null, null, null)).isEmpty();
        check("geri alindi");
    }

    @Test
    void birVerIkiAl_bizOderiz_farkEnDegerliAracaYerlesir() {
        UUID a = stock(200_000 * TL);
        TradeResponse t = trade(List.of(out(a, 300_000 * TL)),
                List.of(incoming(200_000 * TL, Ownership.DEALER, null), incoming(400_000 * TL, Ownership.DEALER, null)),
                List.of(new InstallmentRequest(today, 300_000 * TL, PaymentMethod.CASH, null, null, true, cash)));
        UUID small = t.incoming().stream().filter(i -> i.valueCents() == 200_000 * TL).findFirst().orElseThrow().vehicleId();
        UUID big = t.incoming().stream().filter(i -> i.valueCents() == 400_000 * TL).findFirst().orElseThrow().vehicleId();

        assertThat(methods(big, PlanDirection.PURCHASE)).containsExactlyInAnyOrder("CASH:30000000:PAID", "TRADE:10000000:PAID");
        assertThat(methods(small, PlanDirection.PURCHASE)).containsExactly("TRADE:20000000:PAID");
        assertThat(methods(a, PlanDirection.SALE)).containsExactly("TRADE:30000000:PAID");
        assertThat(balance(ali)).isZero();
        assertThat(tradeAccount()).isZero();
        assertThat(accountBalance(cash)).isEqualTo((5_000_000 - 200_000 - 300_000) * TL);
        check("takas");
    }

    @Test
    void gelenOrtakArac_takasDegeriPaylaraBolunur_ortaginPayiSermayesindenBaglanir() {
        UUID burak = TestUsers.investor(jdbc, tenant, "Burak");
        capitalService.move(burak, new CapitalRequests.Movement(CapitalRequests.Direction.IN, cash, today, 1_000_000 * TL, null));
        UUID a = stock(800_000 * TL);
        TradeResponse t = trade(List.of(out(a, 1_000_000 * TL)), List.of(incoming(1_000_000 * TL, Ownership.CO_OWNED,
                List.of(new ShareRequest(owner, 5000), new ShareRequest(burak, 5000, null, ContributionSource.CAPITAL, null)))), List.of());

        CapitalResponses.Partner p = partner(burak);
        assertThat(p.boundCents()).as("takas degerinin yarisi araca bagli").isEqualTo(500_000 * TL);
        assertThat(p.cashCents()).isEqualTo(500_000 * TL);
        assertThat(t.differenceCents()).isZero();
        check("ortak takas");

        tradeService.undo(t.id());
        assertThat(partner(burak).boundCents()).isZero();
        check("geri alindi");
    }

    @Test
    void kurallar_konsinyeGelmez_farkTutmazsaReddedilir_gelenAracSatildiysaGeriAlinmaz() {
        UUID a = stock(500_000 * TL);
        expectError(1072, () -> trade(List.of(out(a, 600_000 * TL)), List.of(incoming(400_000 * TL, Ownership.CONSIGNMENT, null)), List.of()));
        expectError(1072, () -> trade(List.of(out(a, 600_000 * TL)), List.of(incoming(400_000 * TL, Ownership.DEALER, null)), List.of()));
        expectError(1072, () -> trade(List.of(out(a, 600_000 * TL), out(a, 600_000 * TL)),
                List.of(incoming(1_200_000 * TL, Ownership.DEALER, null)), List.of()));
        // Takas satiri normal satista kullanilamaz
        expectError(1072, () -> vehicleService.sell(a, new VehicleSaleRequest(today, veli, null, 600_000 * TL,
                List.of(new InstallmentRequest(today, 600_000 * TL, PaymentMethod.TRADE, null, null, true, null)), null)));
        assertThat(status(a)).isEqualTo("IN_STOCK");
        check("reddedildi");

        TradeResponse t = trade(List.of(out(a, 600_000 * TL)), List.of(incoming(600_000 * TL, Ownership.DEALER, null)), List.of());
        UUID in = t.incoming().get(0).vehicleId();
        vehicleService.sell(in, new VehicleSaleRequest(today, veli, null, 650_000 * TL,
                List.of(new InstallmentRequest(today, 650_000 * TL, PaymentMethod.CASH, null, null, true, cash)), null));
        expectError(1073, () -> tradeService.undo(t.id()));
        check("gelen satildi");
    }

    // ------------------------------------------------------------------ yardimcilar

    private TradeResponse trade(List<TradeRequest.Outgoing> outs, List<VehicleRequest> ins, List<InstallmentRequest> difference) {
        return tradeService.create(new TradeRequest(today, ali, null, outs, ins, difference, null));
    }

    private static TradeRequest.Outgoing out(UUID vehicle, long value) {
        return new TradeRequest.Outgoing(vehicle, value);
    }

    private VehicleRequest incoming(long value, Ownership ownership, List<ShareRequest> shares) {
        return new VehicleRequest("06 TK " + (100 + ++plates), "Renault", "Clio", (short) 2019, Fuel.DIESEL, Transmission.MANUAL,
                90_000, null, null, null, today, null, null, value, null, null, null, ownership,
                ownership == Ownership.CONSIGNMENT ? owner : null,
                ownership == Ownership.CONSIGNMENT ? com.galeri.app.model.enums.CommissionType.FIXED : null, null,
                ownership == Ownership.CONSIGNMENT ? 1_000L : null, shares, null, null, null, null, null);
    }

    private UUID stock(long price) {
        return vehicleService.create(new VehicleRequest("34 TK " + (100 + ++plates), "Fiat", "Egea", (short) 2022, Fuel.GASOLINE,
                Transmission.MANUAL, 10_000, null, null, null, today, null, null, price, price, cash, null, null, null, null, null, null,
                null, null, null, null, null, null)).vehicle().id();
    }

    private static InstallmentRequest note(LocalDate due, long cents) {
        return new InstallmentRequest(due, cents, PaymentMethod.PROMISSORY_NOTE, null, null, false, null);
    }

    private PaymentPlanResponse plan(UUID vehicle, PlanDirection direction) {
        return paymentPlanService.plans(vehicle).stream().filter(p -> p.direction() == direction).findFirst().orElseThrow();
    }

    /** Planin satirlari "YONTEM:tutar:durum" olarak (durum PAID ya da OPEN). */
    private List<String> methods(UUID vehicle, PlanDirection direction) {
        return plan(vehicle, direction).installments().stream()
                .map(i -> i.method() + ":" + i.amountCents() + ":" + (i.status() == InstallmentStatus.PAID ? "PAID" : "OPEN")).toList();
    }

    private CapitalResponses.Partner partner(UUID user) {
        return capitalService.partners().stream().filter(x -> x.userId().equals(user)).findFirst().orElseThrow();
    }

    private String status(UUID vehicle) {
        return jdbc.queryForObject("select status from vehicle where id = ?", String.class, vehicle);
    }

    private long accountBalance(UUID account) {
        Long b = jdbc.queryForObject("""
                select coalesce((select sum(amount_cents) from ledger_entry where target_account_id = ?), 0)
                     - coalesce((select sum(amount_cents) from ledger_entry where source_account_id = ?), 0)
                """, Long.class, account, account);
        return b == null ? 0 : b;
    }

    private long tradeAccount() {
        List<UUID> ids = jdbc.queryForList("select id from account where tenant_id = ? and type = 'TRADE'", UUID.class, tenant);
        return ids.stream().mapToLong(this::accountBalance).sum();
    }

    private long balance(UUID contact) {
        List<UUID> ids = jdbc.queryForList("select id from account where tenant_id = ? and type = 'BALANCE' and contact_id = ?",
                UUID.class, tenant, contact);
        return ids.stream().mapToLong(this::accountBalance).sum();
    }

    private void check(String step) {
        new LedgerInvariants(jdbc, capitalService, coOwnershipService).check(tenant, step);
    }

    private static void expectError(int code, ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOf(ApplicationRuntimeException.class)
                .extracting(e -> ((ApplicationRuntimeException) e).getError_code()).isEqualTo(code);
    }
}
