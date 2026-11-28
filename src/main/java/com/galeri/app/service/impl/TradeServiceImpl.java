package com.galeri.app.service.impl;

import com.galeri.app.exception.runtime.InvalidDateException;
import com.galeri.app.exception.runtime.InvalidTradeException;
import com.galeri.app.exception.runtime.RecordNotFoundException;
import com.galeri.app.exception.runtime.SourceNotBelongToTenantException;
import com.galeri.app.exception.runtime.TradeHasPaymentsException;
import com.galeri.app.exception.runtime.TradeLockedException;
import com.galeri.app.exception.runtime.VehicleAlreadySoldException;
import com.galeri.app.model.entity.Contact;
import com.galeri.app.model.entity.Installment;
import com.galeri.app.model.entity.PanelUser;
import com.galeri.app.model.entity.PaymentPlan;
import com.galeri.app.model.entity.PaymentPlanVehicle;
import com.galeri.app.model.entity.Trade;
import com.galeri.app.model.entity.TradeVehicle;
import com.galeri.app.model.entity.Vehicle;
import com.galeri.app.model.enums.Ownership;
import com.galeri.app.model.enums.PaymentMethod;
import com.galeri.app.model.enums.PlanDirection;
import com.galeri.app.model.enums.TradeDirection;
import com.galeri.app.model.enums.VehicleStatus;
import com.galeri.app.model.request.BasketSaleRequest;
import com.galeri.app.model.request.InstallmentRequest;
import com.galeri.app.model.request.TradeRequest;
import com.galeri.app.model.request.VehicleRequest;
import com.galeri.app.model.request.VehicleSaleRequest;
import com.galeri.app.model.response.ContactSummary;
import com.galeri.app.model.response.StaffSummary;
import com.galeri.app.model.response.TradeResponse;
import com.galeri.app.repository.ContactRepository;
import com.galeri.app.repository.InstallmentRepository;
import com.galeri.app.repository.PanelUserRepository;
import com.galeri.app.repository.PaymentPlanRepository;
import com.galeri.app.repository.PaymentPlanVehicleRepository;
import com.galeri.app.repository.TradeRepository;
import com.galeri.app.repository.TradeVehicleRepository;
import com.galeri.app.repository.VehicleRepository;
import com.galeri.app.security.CurrentUser;
import com.galeri.app.service.CoOwnershipService;
import com.galeri.app.service.LedgerService;
import com.galeri.app.service.PaymentPlanService;
import com.galeri.app.service.TradeService;
import com.galeri.app.service.VehicleService;
import com.galeri.app.util.PlateUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Takas (V40). Defterde ayri bir yapi yok:
 * <ul>
 *   <li>Verilen araclar bugunku satis (tek arac) ya da toplu satis (birden fazla) gibi: INCOME -> BALANCE(kisi).</li>
 *   <li>Gelen araclar bugunku planli alis gibi: BALANCE(kisi) -> VEHICLE. Gelen arac galerinin ya da ortakli olabilir.</li>
 *   <li>Takasla kapanan kisim (iki tarafin kucugu) planlarda TRADE taksitidir, aninda odenmis: satista BALANCE(kisi) -> TRADE,
 *       alista TRADE -> BALANCE(kisi). Iki taraf esit; takas ara hesabi 0 kalir, kisinin carisinde sadece fark kalir.</li>
 *   <li>Fark bizdeyse satis planinda (kisi oder), karsidaysa gelen araclarin alis planlarinda (biz oderiz).</li>
 * </ul>
 * Ortak arac kurallari degismez: gelen ortak aracta takas satiri nakit odeme gibi paylara bolunur (ortagin payi sermayesinden
 * ya da cebinden), verilen ortak / konsinye aracin satisi bugunku gibi kapanir (paylar sermayede kalir).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TradeServiceImpl implements TradeService {

    private final TradeRepository tradeRepository;
    private final TradeVehicleRepository tradeVehicleRepository;
    private final VehicleRepository vehicleRepository;
    private final ContactRepository contactRepository;
    private final PanelUserRepository panelUserRepository;
    private final PaymentPlanRepository planRepository;
    private final InstallmentRepository installmentRepository;
    private final PaymentPlanVehicleRepository basketRepository;
    private final VehicleService vehicleService;
    private final PaymentPlanService paymentPlanService;
    private final LedgerService ledgerService;
    private final CoOwnershipService coOwnershipService;

    // ------------------------------------------------------------------ takas

    @Override
    @Transactional
    public TradeResponse create(TradeRequest r) {
        UUID tenantId = CurrentUser.tenantId();
        LocalDate date = r.tradeDate();
        Contact contact = getContact(r.contactId(), tenantId);
        PanelUser handledBy = getStaff(r.handledById(), tenantId);

        // ---- verilen araclar: stokta, farkli, takas gunu alis gununden once olamaz
        List<UUID> outIds = r.outgoing().stream().map(TradeRequest.Outgoing::vehicleId).toList();
        if (new HashSet<>(outIds).size() != outIds.size()) throw new InvalidTradeException("Aynı araç iki kez verilemez");
        List<Vehicle> outs = new ArrayList<>();
        for (UUID id : outIds) {
            Vehicle v = getVehicle(id, tenantId);
            if (v.getStatus() != VehicleStatus.IN_STOCK) throw new VehicleAlreadySoldException();
            if (date.isBefore(v.getPurchaseDate())) throw new InvalidDateException();
            outs.add(v);
        }
        List<Long> outValues = r.outgoing().stream().map(TradeRequest.Outgoing::valueCents).toList();

        // ---- gelen araclar: takas degeri dolu, konsinye ve kullanicidan alim yok (araci kisiden satin aliyoruz)
        for (VehicleRequest q : r.incoming()) {
            if (q.actualPurchaseCents() == null || q.actualPurchaseCents() <= 0) {
                throw new InvalidTradeException("Gelen her aracın takas değerini girin");
            }
            if (q.ownershipOrDefault() == Ownership.CONSIGNMENT) {
                throw new InvalidTradeException("Takasla gelen araç konsinye olamaz; galerinin ya da ortaklı olur");
            }
            if (q.sellerUserId() != null) throw new InvalidTradeException("Takasta satıcı takas yapılan kişidir");
        }
        Set<String> inPlates = new HashSet<>();
        for (VehicleRequest q : r.incoming()) {
            if (!inPlates.add(PlateUtil.normalize(q.plate()))) throw new InvalidTradeException("Aynı plaka iki kez girilmiş");
        }
        List<Long> inValues = r.incoming().stream().map(VehicleRequest::actualPurchaseCents).toList();

        // ---- fark: toplami farka esit; takas satiri ve elden evrak (ciro) fark planinda olmaz
        long outTotal = outValues.stream().mapToLong(Long::longValue).sum();
        long inTotal = inValues.stream().mapToLong(Long::longValue).sum();
        long diff = outTotal - inTotal;
        List<InstallmentRequest> rows = r.difference() == null ? List.of() : r.difference();
        for (InstallmentRequest row : rows) {
            if (row.method() == PaymentMethod.TRADE || row.endorseInstallmentId() != null) {
                throw new InvalidTradeException("Fark planında takas satırı ya da ciro olamaz");
            }
        }
        long rowSum = rows.stream().mapToLong(InstallmentRequest::amountCents).sum();
        if (rowSum != Math.abs(diff)) {
            throw new InvalidTradeException(diff == 0 ? "Fark yok; fark planı boş olmalı" : "Fark planının toplamı farka eşit olmalı");
        }
        long covered = Math.min(outTotal, inTotal);   // takasla kapanan

        String outLabel = plates(outs.stream().map(Vehicle::getPlate).toList());
        String inLabel = plates(r.incoming().stream().map(q -> PlateUtil.normalize(q.plate())).toList());

        // ---- 1) verilen araclar: satis (tek arac plan, birden fazla sepet); takasla kapanan + (bizdeyse) fark
        List<InstallmentRequest> saleRows = new ArrayList<>();
        saleRows.add(tradeRow(date, covered, inLabel + " karşılığı"));
        if (diff > 0) saleRows.addAll(rows);
        UUID handledById = handledBy == null ? null : handledBy.getId();
        for (int k = 0; k < outs.size(); k++) {
            Vehicle v = outs.get(k);
            v.setStatus(VehicleStatus.SOLD);
            v.setSaleDate(date);
            v.setBuyer(contact);
            v.setSoldBy(handledBy);
            v.setSalePriceCents(outValues.get(k));
        }
        if (outs.size() == 1) {
            paymentPlanService.recordSale(outs.get(0), contact,
                    new VehicleSaleRequest(date, contact.getId(), handledById, outValues.get(0), saleRows, null));
        } else {
            List<BasketSaleRequest.Item> items = IntStream.range(0, outs.size())
                    .mapToObj(k -> new BasketSaleRequest.Item(outs.get(k).getId(), outValues.get(k))).toList();
            paymentPlanService.recordBasketSale(outs, outValues, contact,
                    new BasketSaleRequest(date, contact.getId(), handledById, items, saleRows));
        }
        for (Vehicle v : outs) {
            ledgerService.syncConsignmentSettlement(v);   // konsinyede sahibine borc
            coOwnershipService.onSale(v, List.of());      // ortak aracta kar paylari sermayede kalir
        }

        // ---- 2) gelen araclar: planli alis; takas satiri + (karsidaysa) fark
        List<List<InstallmentRequest>> plans = incomingPlans(inValues, diff < 0 ? rows : List.of(), date, outLabel + " karşılığı");
        List<UUID> inIds = new ArrayList<>();
        for (int k = 0; k < r.incoming().size(); k++) {
            VehicleRequest q = r.incoming().get(k);
            VehicleRequest purchase = new VehicleRequest(q.plate(), q.make(), q.model(), q.modelYear(), q.fuel(), q.transmission(),
                    q.mileageKm(), q.color(), q.tramerCents(), q.notes(), date, contact.getId(), handledById,
                    q.actualPurchaseCents(), q.officialPurchaseCents() != null ? q.officialPurchaseCents() : q.actualPurchaseCents(),
                    null, plans.get(k), q.ownershipOrDefault(), null, null, null, null, q.shares(), q.addToCatalog(), q.catalogModel(),
                    q.shopCutType(), q.shopCutRateBp(), q.shopCutCents(), null, null, null, q.shortfallLoans(),
                    q.importStatus(), q.inspectionValidUntil());
            inIds.add(vehicleService.createForTrade(purchase).vehicle().id());
        }

        // ---- 3) takas kaydi
        Trade trade = new Trade();
        trade.setTenantId(tenantId);
        trade.setContact(contact);
        trade.setTradeDate(date);
        trade.setHandledBy(handledBy);
        trade.setCreatedBy(panelUserRepository.getReferenceById(CurrentUser.principal().userId()));
        trade.setDescription(blankToNull(r.description()));
        trade = tradeRepository.save(trade);
        for (int k = 0; k < outs.size(); k++) link(trade, outs.get(k).getId(), TradeDirection.OUT, outValues.get(k));
        for (int k = 0; k < inIds.size(); k++) link(trade, inIds.get(k), TradeDirection.IN, inValues.get(k));
        log.info("Takas kaydedildi: tradeId={}, verilen={}, gelen={}, fark={}", trade.getId(), outs.size(), inIds.size(), diff);
        return toResponse(trade, tradeVehicleRepository.findByTradeIdOrderByCreatedAtAscIdAsc(trade.getId()));
    }

    /**
     * Gelen araclarin alis planlari. Biz odersek fark satirlari once en degerli araclara yerlesir (aracin bedelini asan satir
     * bolunur); aracin kalan kismi takas satiridir. Her planin toplami aracin bedeli, takas satirlari toplami takasla kapanan tutar.
     */
    static List<List<InstallmentRequest>> incomingPlans(List<Long> values, List<InstallmentRequest> rows, LocalDate date, String label) {
        int m = values.size();
        long[] left = values.stream().mapToLong(Long::longValue).toArray();
        List<List<InstallmentRequest>> plans = new ArrayList<>();
        for (int k = 0; k < m; k++) plans.add(new ArrayList<>());
        List<Integer> order = IntStream.range(0, m).boxed()
                .sorted(Comparator.comparing((Integer k) -> values.get(k)).reversed()).toList();
        List<InstallmentRequest> sorted = new ArrayList<>(rows);
        sorted.sort(Comparator.comparing(InstallmentRequest::dueDate));
        int o = 0;
        for (InstallmentRequest row : sorted) {
            long amount = row.amountCents();
            while (amount > 0) {
                int k = order.get(o);
                if (left[k] == 0) {
                    o++;
                    continue;
                }
                long take = Math.min(amount, left[k]);
                plans.get(k).add(withAmount(row, take));
                left[k] -= take;
                amount -= take;
            }
        }
        for (int k = 0; k < m; k++) {
            if (left[k] > 0) plans.get(k).add(tradeRow(date, left[k], label));
        }
        return plans;
    }

    private static InstallmentRequest tradeRow(LocalDate date, long amountCents, String description) {
        return new InstallmentRequest(date, amountCents, PaymentMethod.TRADE, null, null, true, null, null, null,
                description.length() > 500 ? description.substring(0, 500) : description, null);
    }

    private static InstallmentRequest withAmount(InstallmentRequest row, long amountCents) {
        return new InstallmentRequest(row.dueDate(), amountCents, row.method(), row.noteNo(), row.payerId(), row.paidNow(),
                row.accountId(), row.bankName(), row.drawerName(), row.description(), null);
    }

    private static String plates(List<String> plates) {
        return String.join(", ", plates);
    }

    private void link(Trade trade, UUID vehicleId, TradeDirection direction, long valueCents) {
        TradeVehicle tv = new TradeVehicle();
        tv.setTenantId(trade.getTenantId());
        tv.setTradeId(trade.getId());
        tv.setVehicleId(vehicleId);
        tv.setDirection(direction);
        tv.setValueCents(valueCents);
        tradeVehicleRepository.save(tv);
    }

    // ------------------------------------------------------------------ geri alma

    @Override
    @Transactional
    public void undo(UUID id) {
        Trade trade = getTrade(id);
        List<TradeVehicle> links = tradeVehicleRepository.findByTradeIdOrderByCreatedAtAscIdAsc(id);
        List<TradeVehicle> outs = links.stream().filter(l -> l.getDirection() == TradeDirection.OUT).toList();
        List<TradeVehicle> ins = links.stream().filter(l -> l.getDirection() == TradeDirection.IN).toList();
        Map<UUID, Vehicle> vehicles = vehicleRepository.findAllById(links.stream().map(TradeVehicle::getVehicleId).toList()).stream()
                .collect(Collectors.toMap(Vehicle::getId, Function.identity()));

        // Gelen araclar hala stokta olmali (satildiysa, baska takasta verildiyse once o geri alinir)
        for (TradeVehicle l : ins) {
            Vehicle v = vehicles.get(l.getVehicleId());
            if (v.getStatus() != VehicleStatus.IN_STOCK) {
                throw new TradeLockedException("Takasla gelen " + v.getPlate() + " satılmış. Önce onun satışını geri alın.");
            }
        }

        // Planlar: verilenlerin satis plani (tek ya da sepet), gelenlerin alis planlari
        Set<UUID> planIds = new LinkedHashSet<>();
        for (TradeVehicle l : outs) {
            Optional<PaymentPlanVehicle> basket = basketRepository.findByVehicleId(l.getVehicleId());
            if (basket.isPresent()) planIds.add(basket.get().getPlanId());
            else planRepository.findByVehicleIdAndDirection(l.getVehicleId(), PlanDirection.SALE).map(PaymentPlan::getId).ifPresent(planIds::add);
        }
        for (TradeVehicle l : ins) {
            planRepository.findByVehicleIdAndDirection(l.getVehicleId(), PlanDirection.PURCHASE).map(PaymentPlan::getId).ifPresent(planIds::add);
        }
        List<Installment> installments = installmentRepository.findByPlanIds(new ArrayList<>(planIds));
        // Takas gunu odenenler (takas satirlari, pesin fark) kendiliginden geri alinir; sonradan yapilan odeme once geri alinmali
        if (installments.stream().anyMatch(i -> i.isPaid() && !i.isDownPayment())) throw new TradeHasPaymentsException();
        for (Installment i : installments) {
            if (!i.isPaid()) continue;
            ledgerService.reverse(i.getPaidEntryId());
            i.setPaidEntryId(null);
            i.setPaidAt(null);
        }
        installmentRepository.flush();

        // Once gelenler kaldirilir (plaka cakismasi olmasin), sonra verilenlerin satisi geri alinir (sepet birlikte)
        for (TradeVehicle l : ins) vehicleService.removeForTrade(l.getVehicleId());
        if (!outs.isEmpty()) vehicleService.undoSaleForTrade(outs.get(0).getVehicleId());

        tradeVehicleRepository.deleteAll(links);
        tradeRepository.delete(trade);
        log.info("Takas geri alindi: tradeId={}", id);
    }

    // ------------------------------------------------------------------ okuma

    @Override
    @Transactional(readOnly = true)
    public List<TradeResponse> list() {
        List<Trade> trades = tradeRepository.findByTenantIdOrderByTradeDateDescCreatedAtDesc(CurrentUser.tenantId());
        if (trades.isEmpty()) return List.of();
        Map<UUID, List<TradeVehicle>> byTrade = tradeVehicleRepository.findByTradeIdIn(trades.stream().map(Trade::getId).toList()).stream()
                .sorted(Comparator.comparing(TradeVehicle::getCreatedAt).thenComparing(TradeVehicle::getId))
                .collect(Collectors.groupingBy(TradeVehicle::getTradeId));
        return trades.stream().map(t -> toResponse(t, byTrade.getOrDefault(t.getId(), List.of()))).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public TradeResponse get(UUID id) {
        Trade trade = getTrade(id);
        return toResponse(trade, tradeVehicleRepository.findByTradeIdOrderByCreatedAtAscIdAsc(id));
    }

    private TradeResponse toResponse(Trade t, List<TradeVehicle> links) {
        Map<UUID, Vehicle> vehicles = vehicleRepository.findAllById(links.stream().map(TradeVehicle::getVehicleId).toList()).stream()
                .collect(Collectors.toMap(Vehicle::getId, Function.identity()));
        List<TradeResponse.Item> outgoing = items(links, TradeDirection.OUT, vehicles);
        List<TradeResponse.Item> incoming = items(links, TradeDirection.IN, vehicles);
        long out = outgoing.stream().mapToLong(TradeResponse.Item::valueCents).sum();
        long in = incoming.stream().mapToLong(TradeResponse.Item::valueCents).sum();
        Contact c = t.getContact();
        PanelUser h = t.getHandledBy();
        return new TradeResponse(t.getId(), t.getTradeDate(), new ContactSummary(c.getId(), c.getName(), c.getPhone()),
                h == null ? null : new StaffSummary(h.getId(), h.getFullName()), t.getDescription(), outgoing, incoming, out, in, out - in);
    }

    private static List<TradeResponse.Item> items(List<TradeVehicle> links, TradeDirection direction, Map<UUID, Vehicle> vehicles) {
        return links.stream().filter(l -> l.getDirection() == direction).map(l -> {
            Vehicle v = vehicles.get(l.getVehicleId());
            return new TradeResponse.Item(v.getId(), v.getPlate(), v.getMake(), v.getModel(), v.getModelYear(), v.getStatus(), l.getValueCents());
        }).toList();
    }

    // ------------------------------------------------------------------ yardimcilar

    private Trade getTrade(UUID id) {
        Trade trade = tradeRepository.findById(id).orElseThrow(RecordNotFoundException::new);
        if (!trade.getTenantId().equals(CurrentUser.tenantId())) throw new SourceNotBelongToTenantException();
        return trade;
    }

    private Vehicle getVehicle(UUID id, UUID tenantId) {
        Vehicle vehicle = vehicleRepository.findById(id).orElseThrow(RecordNotFoundException::new);
        if (!vehicle.getTenantId().equals(tenantId)) throw new SourceNotBelongToTenantException();
        if (vehicle.getStatus() == VehicleStatus.REMOVED) throw new RecordNotFoundException();
        return vehicle;
    }

    private Contact getContact(UUID id, UUID tenantId) {
        Contact contact = contactRepository.findById(id).orElseThrow(RecordNotFoundException::new);
        if (!contact.getTenantId().equals(tenantId)) throw new SourceNotBelongToTenantException();
        return contact;
    }

    private PanelUser getStaff(UUID id, UUID tenantId) {
        if (id == null) return null;
        PanelUser staff = panelUserRepository.findById(id).orElseThrow(RecordNotFoundException::new);
        if (staff.getTenant() == null || !staff.getTenant().getId().equals(tenantId)) throw new SourceNotBelongToTenantException();
        return staff;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
