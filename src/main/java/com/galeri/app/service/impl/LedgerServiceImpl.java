package com.galeri.app.service.impl;

import com.galeri.app.exception.runtime.InvalidDateException;
import com.galeri.app.exception.runtime.ClosedAccountException;
import com.galeri.app.exception.runtime.BankAccountNotRemovableException;
import com.galeri.app.exception.runtime.NotAPartnerException;
import com.galeri.app.exception.runtime.HolderTransferExceededException;
import com.galeri.app.exception.runtime.CategoryDepthLimitException;
import com.galeri.app.exception.runtime.CommissionExceedsSaleException;
import com.galeri.app.exception.runtime.ConsignorCashNegativeException;
import com.galeri.app.exception.runtime.CorrectionNotCorrectableException;
import com.galeri.app.exception.runtime.EntryAlreadyCorrectedException;
import com.galeri.app.exception.runtime.InvalidAccountException;
import com.galeri.app.exception.runtime.InvalidCategoryException;
import com.galeri.app.exception.runtime.LinkedEntryException;
import com.galeri.app.exception.runtime.NotAnExpenseException;
import com.galeri.app.exception.runtime.OpeningBalanceExistsException;
import com.galeri.app.exception.runtime.PocketExpenseNotAllowedException;
import com.galeri.app.exception.runtime.RecordNotFoundException;
import com.galeri.app.exception.runtime.SameAccountException;
import com.galeri.app.exception.runtime.SourceNotBelongToTenantException;
import com.galeri.app.model.entity.Account;
import com.galeri.app.model.entity.Contact;
import com.galeri.app.model.entity.ExpenseCategory;
import com.galeri.app.model.entity.LedgerEntry;
import com.galeri.app.model.entity.PanelUser;
import com.galeri.app.model.entity.Vehicle;
import com.galeri.app.model.entity.VehiclePocketExpense;
import com.galeri.app.model.enums.AccountType;
import com.galeri.app.model.enums.ExpenseRoot;
import com.galeri.app.model.enums.LedgerEntryType;
import com.galeri.app.model.enums.Ownership;
import com.galeri.app.model.enums.PlanDirection;
import com.galeri.app.model.enums.VehicleStatus;
import com.galeri.app.model.request.AccountRequest;
import com.galeri.app.model.request.CapitalRequests;
import com.galeri.app.model.request.ContactPaymentRequest;
import com.galeri.app.model.request.ExpenseRequest;
import com.galeri.app.model.response.AccountResponse;
import com.galeri.app.model.response.AccountSummary;
import com.galeri.app.model.response.CategoryResponse;
import com.galeri.app.model.response.LedgerEntryResponse;
import com.galeri.app.model.response.PocketExpenseResponse;
import com.galeri.app.model.response.ShareResponse;
import com.galeri.app.model.response.VehicleCost;
import com.galeri.app.model.response.VehicleRef;
import com.galeri.app.repository.AccountRepository;
import com.galeri.app.repository.ContactRepository;
import com.galeri.app.repository.ExpenseCategoryRepository;
import com.galeri.app.repository.InstallmentRepository;
import com.galeri.app.repository.LedgerEntryRepository;
import com.galeri.app.repository.PanelUserRepository;
import com.galeri.app.repository.PaymentPlanRepository;
import com.galeri.app.repository.VehiclePocketExpenseRepository;
import com.galeri.app.repository.VehicleRepository;
import com.galeri.app.security.CurrentUser;
import com.galeri.app.service.CoOwnershipService;
import com.galeri.app.service.LedgerService;
import com.galeri.app.util.ConsignmentMath;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class LedgerServiceImpl implements LedgerService {

    static final int LIST_LIMIT = 300;
    static final int CATEGORY_MAX_DEPTH = 3;
    private static final Locale TURKISH = Locale.forLanguageTag("tr");

    private final AccountRepository accountRepository;
    private final LedgerEntryRepository entryRepository;
    private final ExpenseCategoryRepository categoryRepository;
    private final VehicleRepository vehicleRepository;
    private final PanelUserRepository panelUserRepository;
    private final InstallmentRepository installmentRepository;
    private final ContactRepository contactRepository;
    private final CoOwnershipService coOwnershipService;
    private final PaymentPlanRepository planRepository;
    private final VehiclePocketExpenseRepository pocketExpenseRepository;
    private final com.galeri.app.service.NetWorthService netWorthService;

    // ------------------------------------------------------------------ hesaplar

    @Override
    @Transactional
    public List<AccountResponse> moneyAccounts() {
        UUID tenantId = CurrentUser.tenantId();
        systemAccount(tenantId, AccountType.CASH);
        Map<UUID, Long> balances = balances(tenantId);
        return accountRepository.findByTenantIdAndTypeInOrderByCreatedAtAsc(tenantId, List.of(AccountType.CASH, AccountType.BANK))
                .stream()
                // Kaldirilan (arsivlenen) banka gorunmez; sonradan bir duzeltmeyle parasi olursa para kaybolmasin diye yine gorunur
                .filter(a -> !a.isClosed() || balances.getOrDefault(a.getId(), 0L) != 0)
                .sorted(Comparator.comparing(Account::getType))   // once kasa, sonra bankalar (eklenme sirasiyla)
                .map(a -> new AccountResponse(a.getId(), a.getType(), a.getName(), balances.getOrDefault(a.getId(), 0L)))
                .toList();
    }

    @Override
    @Transactional
    public AccountResponse addBank(AccountRequest request) {
        Account a = new Account();
        a.setTenantId(CurrentUser.tenantId());
        a.setType(AccountType.BANK);
        a.setName(request.name().trim());
        Account saved = accountRepository.save(a);
        return new AccountResponse(saved.getId(), saved.getType(), saved.getName(), 0L);
    }

    @Override
    @Transactional
    public AccountResponse renameBank(UUID accountId, AccountRequest request) {
        Account a = getBank(accountId);
        a.setName(request.name().trim());
        return new AccountResponse(a.getId(), a.getType(), a.getName(), balances(a.getTenantId()).getOrDefault(a.getId(), 0L));
    }

    @Override
    @Transactional
    public void removeBank(UUID accountId) {
        Account a = getBank(accountId);
        if (!entryRepository.existsBySourceAccount_IdOrTargetAccount_Id(a.getId(), a.getId())) {
            accountRepository.delete(a);   // hic kullanilmamis (yanlislikla acilmis): tamamen silinir
            return;
        }
        if (balances(a.getTenantId()).getOrDefault(a.getId(), 0L) != 0) throw new BankAccountNotRemovableException();
        a.setClosed(true);   // hareketleri silinmez: hesap arsivlenir
    }

    /** Bu galerinin acik banka hesabi (kasa ve diger hesap turleri duzenlenmez / kaldirilmaz). */
    private Account getBank(UUID id) {
        Account a = getAccount(id);
        if (a.getType() != AccountType.BANK || a.isClosed()) throw new InvalidAccountException();
        return a;
    }

    // ------------------------------------------------------------------ hareketler

    @Override
    @Transactional(readOnly = true)
    public List<LedgerEntryResponse> entries(UUID accountId) {
        UUID tenantId = CurrentUser.tenantId();
        PageRequest page = PageRequest.of(0, LIST_LIMIT);
        List<LedgerEntry> list;
        if (CurrentUser.isInvestor()) {
            // Sermayedar: kendi sermaye ve cari hesabina dokunan hareketler (hesap secimi yok sayilir)
            UUID me = CurrentUser.principal().userId();
            Map<UUID, LedgerEntry> mine = new java.util.LinkedHashMap<>();
            for (AccountType type : List.of(AccountType.CAPITAL, AccountType.BALANCE)) {
                Account own = userAccount(tenantId, me, type);
                if (own != null) entryRepository.accountEntries(tenantId, own.getId(), page).forEach(e -> mine.put(e.getId(), e));
            }
            entryRepository.holderTransfers(tenantId, me, page).forEach(e -> mine.put(e.getId(), e));   // parasinin tasindigi transferler
            list = mine.values().stream().sorted(java.util.Comparator.comparing(LedgerEntry::getEntryDate)
                    .thenComparing(LedgerEntry::getCreatedAt, java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())).reversed()).toList();
        } else if (accountId == null) {
            list = entryRepository.list(tenantId, page);
        } else {
            getAccount(accountId);
            list = entryRepository.accountEntries(tenantId, accountId, page);
        }
        return toResponse(list);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LedgerEntryResponse> otherIncomeEntries(LocalDate from, LocalDate to) {
        if (to.isBefore(from)) throw new InvalidDateException();
        return toResponse(entryRepository.otherIncomeEntries(CurrentUser.tenantId(), from, to));
    }

    @Override
    @Transactional
    public LedgerEntryResponse addExpense(ExpenseRequest r) {
        return toResponse(afterExpense(writeExpense(r)), false);
    }

    @Override
    @Transactional
    public LedgerEntryResponse addIncome(com.galeri.app.model.request.IncomeRequest r) {
        UUID tenantId = CurrentUser.tenantId();
        Account target = getMoneyAccount(r.targetAccountId());
        Vehicle vehicle = r.vehicleId() == null ? null : getVehicle(r.vehicleId());
        ExpenseCategory category = findOrCreateCategory(tenantId, ExpenseRoot.INCOME, r.categoryId(), r.categoryName(), r.parentCategoryId());
        LedgerEntry e = newEntry(tenantId, LedgerEntryType.OTHER_INCOME, systemAccount(tenantId, AccountType.INCOME), target,
                r.amountCents(), r.date());
        e.setVehicle(vehicle);
        e.setCategory(category);
        e.setDescription(blankToNull(r.description()));
        return toResponse(entryRepository.save(e), false);
    }

    @Override
    @Transactional
    public List<LedgerEntryResponse> addExpenses(List<ExpenseRequest> requests) {
        List<LedgerEntryResponse> result = new ArrayList<>(requests.size());
        for (ExpenseRequest r : requests) result.add(toResponse(afterExpense(writeExpense(r)), false));
        return result;
    }

    @Override
    @Transactional
    public LedgerEntryResponse updateExpense(UUID entryId, ExpenseRequest r) {
        // Defter degismez: eski masraf terslenir, yeni degerlerle yeni masraf yazilir (ayni transaction)
        afterExpense(writeReversal(changeableExpense(entryId)));
        return toResponse(afterExpense(writeExpense(r)), false);
    }

    @Override
    @Transactional
    public LedgerEntryResponse deleteExpense(UUID entryId) {
        // Silme = ters kayit: para kasaya / bankaya geri doner, arac maliyetinden duser
        return toResponse(afterExpense(writeReversal(changeableExpense(entryId))), false);
    }

    /**
     * Satilmis ortak araca masraf girildi / degisti: kar degisti, ortaklarin kar paylari yeniden yazilir.
     * Stoktaki aracta masraf ortagin sermayesinden dusmez; satista kardan duser.
     */
    private LedgerEntry afterExpense(LedgerEntry e) {
        Vehicle v = e.getVehicle();
        if (v != null && v.getOwnership() == Ownership.CO_OWNED && v.getStatus() != VehicleStatus.IN_STOCK) {
            entryRepository.flush();
            coOwnershipService.resyncProfitShares(v);
        }
        return e;
    }

    /** Duzenlenip silinebilecek masraf: bu galerinin, gecerli (duzeltme degil, duzeltilmemis) arac masrafi ya da genel gideri. */
    private LedgerEntry changeableExpense(UUID entryId) {
        LedgerEntry original = reversible(entryId);
        if (original.getType() != LedgerEntryType.VEHICLE_EXPENSE && original.getType() != LedgerEntryType.GENERAL_EXPENSE) {
            throw new NotAnExpenseException();
        }
        return original;
    }

    private LedgerEntry writeExpense(ExpenseRequest r) {
        UUID tenantId = CurrentUser.tenantId();
        Vehicle vehicle = r.vehicleId() != null ? getVehicle(r.vehicleId()) : null;
        // Cepten (dukkan sahibinin cebinden, elden): kasa / banka degismez, kaynak dukkan sahibinin sermayesi. Genel giderde
        // kimsenin sermayesi dusmez; galeri / ortak arac masrafinda (Kasim 2026) arac maliyetine eklenir, dukkan sahibinin
        // sermayesi o kadar artar (cepten alis gibi). Konsinye araca cepten ayri uctan yazilir (sadece takip), burada sayilmaz.
        boolean pocket = Boolean.TRUE.equals(r.paidByOwner())
                && (vehicle == null || vehicle.getOwnership() != Ownership.CONSIGNMENT);
        if (!pocket && r.sourceAccountId() == null) throw new InvalidAccountException();
        Account source = pocket ? ownerCapitalAccount(tenantId) : getMoneyAccount(r.sourceAccountId());

        Account target;
        ExpenseRoot root;
        LedgerEntryType type;
        if (vehicle != null) {
            root = ExpenseRoot.VEHICLE;
            type = LedgerEntryType.VEHICLE_EXPENSE;
            // Konsinye arac (Kasim 2026): masraf girildigi anda secilen kasa / bankadan, sahibinin sermayesinden duser
            // (kasa / banka -> CAPITAL(sahibi)); satista bir daha dusulmez, dukkan sahibinin parasina dokunulmaz. Nakitteki
            // parasi yetmiyorsa onay ister (1061); onaylanirsa eksiye duser. Arac bagi kalir.
            if (vehicle.getOwnership() == Ownership.CONSIGNMENT) {
                PanelUser consignor = vehicle.getConsignor();
                if (consignor == null) throw new InvalidAccountException();
                if (!Boolean.TRUE.equals(r.confirmNegative()) && coOwnershipService.cashCapital(consignor) < r.amountCents()) {
                    throw new ConsignorCashNegativeException(consignor.getFullName());
                }
                target = userCapitalAccount(consignor);
            } else {
                target = vehicleAccount(vehicle);
            }
        } else {
            target = systemAccount(tenantId, AccountType.EXPENSE);
            root = ExpenseRoot.GENERAL;
            type = LedgerEntryType.GENERAL_EXPENSE;
        }
        ExpenseCategory category = findOrCreateCategory(tenantId, root, r.categoryId(), r.categoryName(), r.parentCategoryId());

        LedgerEntry e = newEntry(tenantId, type, source, target, r.amountCents(), r.date());
        e.setVehicle(vehicle);
        e.setCategory(category);
        e.setDescription(blankToNull(r.description()));
        return entryRepository.save(e);
    }

    @Override
    @Transactional
    public LedgerEntryResponse correct(UUID entryId) {
        LedgerEntry original = reversible(entryId);
        // Satis, planli alis (saticinin carisinden) ve taksit hareketleri plana bagli: kasa ekranindan terslenirse
        // plan ile defter ayrisir.
        // Cepten alis (sahibinin sermayesinden) da aracin alis bilgisine bagli: arac formundan degisir.
        boolean plannedPurchase = original.getType() == LedgerEntryType.VEHICLE_PURCHASE
                && (original.getSourceAccount().getType() == AccountType.BALANCE
                    || original.getSourceAccount().getType() == AccountType.CAPITAL);
        if (original.getType() == LedgerEntryType.VEHICLE_SALE || original.getType() == LedgerEntryType.CONSIGNMENT_SETTLEMENT
                || plannedPurchase
                || coOwnershipService.isLinkedEntry(original)
                || (original.getType() == LedgerEntryType.OPENING_BALANCE && planRepository.existsByOpeningEntryId(original.getId()))
                || original.getSourceAccount().getType() == AccountType.PORTFOLIO
                || original.getTargetAccount().getType() == AccountType.PORTFOLIO
                || original.getSourceAccount().getType() == AccountType.TRADE
                || original.getTargetAccount().getType() == AccountType.TRADE
                || installmentRepository.existsByPaidEntryId(original.getId())
                || original.getType() == LedgerEntryType.PARTNER_SALE_SETTLEMENT) {
            throw new LinkedEntryException();
        }
        LedgerEntry reversal = writeReversal(original);
        if (original.getType() == LedgerEntryType.VEHICLE_EXPENSE) afterExpense(reversal);
        return toResponse(reversal, false);
    }

    // ------------------------------------------------------------------ odeme plani

    @Override
    @Transactional
    public LedgerEntry writeSale(Vehicle vehicle, Contact payer, long amountCents, LocalDate date) {
        Account income = systemAccount(vehicle.getTenantId(), AccountType.INCOME);
        LedgerEntry e = newEntry(vehicle.getTenantId(), LedgerEntryType.VEHICLE_SALE, income, balanceAccount(payer), amountCents, date);
        e.setVehicle(vehicle);
        e.setDescription("Satış");
        return entryRepository.save(e);
    }

    @Override
    @Transactional
    public LedgerEntry writeDirectSale(Vehicle vehicle, UUID accountId, long amountCents, LocalDate date, String description) {
        Account income = systemAccount(vehicle.getTenantId(), AccountType.INCOME);
        LedgerEntry e = newEntry(vehicle.getTenantId(), LedgerEntryType.VEHICLE_SALE, income, getMoneyAccount(accountId), amountCents, date);
        e.setVehicle(vehicle);
        e.setDescription(description);
        return entryRepository.save(e);
    }

    @Override
    @Transactional   // readOnly degil: ayni islemde hareket kilitlenip terslenebilir
    public java.util.Optional<CapitalEntryInfo> capitalEntryInfo(UUID entryId) {
        return entryRepository.capitalEntryScalars(entryId).stream().findFirst().map(r -> {
            boolean sourceIsCapital = r[2] == AccountType.CAPITAL;
            return new CapitalEntryInfo(!entryRepository.existsByCorrectedEntryId(entryId),
                    (UUID) (sourceIsCapital ? r[3] : r[6]), ((Number) r[0]).longValue(), (LocalDate) r[1],
                    (UUID) (sourceIsCapital ? r[7] : r[4]));
        });
    }

    @Override
    @Transactional
    public void reverseIfActive(UUID entryId) {
        if (entryId == null || entryRepository.existsByCorrectedEntryId(entryId)) return;
        reverse(entryId);
    }

    @Override
    @Transactional
    public LedgerEntry writeSettlement(PlanDirection direction, Vehicle vehicle, Contact payer, UUID accountId,
                                       long amountCents, LocalDate date, String description) {
        Account money = getMoneyAccount(accountId);
        Account balance = balanceAccount(payer);
        LedgerEntry e = direction == PlanDirection.SALE
                ? newEntry(payer.getTenantId(), LedgerEntryType.COLLECTION, balance, money, amountCents, date)
                : newEntry(payer.getTenantId(), LedgerEntryType.PAYMENT, money, balance, amountCents, date);
        e.setVehicle(vehicle);
        e.setDescription(description);
        return entryRepository.save(e);
    }

    @Override
    @Transactional
    public LedgerEntry writeTradeSettlement(PlanDirection direction, Vehicle vehicle, Contact contact, long amountCents,
                                           LocalDate date, String description) {
        Account trade = systemAccount(contact.getTenantId(), AccountType.TRADE);
        Account balance = balanceAccount(contact);
        LedgerEntry e = direction == PlanDirection.SALE
                ? newEntry(contact.getTenantId(), LedgerEntryType.COLLECTION, balance, trade, amountCents, date)
                : newEntry(contact.getTenantId(), LedgerEntryType.PAYMENT, trade, balance, amountCents, date);
        e.setVehicle(vehicle);
        e.setDescription(description);
        return entryRepository.save(e);
    }

    @Override
    @Transactional
    public LedgerEntry writeOpenItems(Contact contact, PlanDirection direction, long amountCents, LocalDate date) {
        Account opening = systemAccount(contact.getTenantId(), AccountType.OPENING);
        Account balance = balanceAccount(contact);
        LedgerEntry e = direction == PlanDirection.SALE
                ? newEntry(contact.getTenantId(), LedgerEntryType.OPENING_BALANCE, opening, balance, amountCents, date)
                : newEntry(contact.getTenantId(), LedgerEntryType.OPENING_BALANCE, balance, opening, amountCents, date);
        e.setDescription(direction == PlanDirection.SALE ? "Geçmiş alacak (senet / çek)" : "Geçmiş borç (senet / çek)");
        return entryRepository.save(e);
    }

    @Override
    @Transactional
    public LedgerEntry creditHolder(UUID holderUserId, UUID tenantId, long amountCents, LocalDate date, String description) {
        Account capital = userAccount(tenantId, holderUserId, AccountType.CAPITAL);
        if (capital == null || capital.isClosed()) return null;   // ortakliktan cikmis: yazilmaz
        LedgerEntry e = newEntry(tenantId, LedgerEntryType.CAPITAL_TRANSFER, capital, systemAccount(tenantId, AccountType.OPENING),
                amountCents, date);
        e.setDescription(description);
        return entryRepository.save(e);
    }

    @Override
    @Transactional
    public LedgerEntry withdrawToUser(UUID userId, UUID tenantId, UUID moneyAccountId, long amountCents, LocalDate date, Vehicle vehicle,
                                      String description) {
        Account capital = userAccount(tenantId, userId, AccountType.CAPITAL);
        if (capital == null) throw new InvalidAccountException();
        LedgerEntry e = newEntry(tenantId, LedgerEntryType.CAPITAL, getMoneyAccount(moneyAccountId), capital, amountCents, date);
        e.setVehicle(vehicle);
        e.setDescription(description);
        return entryRepository.save(e);
    }

    @Override
    @Transactional
    public UUID cashAccountId() {
        return systemAccount(CurrentUser.tenantId(), AccountType.CASH).getId();
    }

    @Override
    @Transactional
    public Endorsement writeEndorsement(Vehicle fromVehicle, Contact from, Vehicle toVehicle, Contact to, long amountCents,
                                        LocalDate date, String inDescription, String outDescription) {
        UUID tenantId = from.getTenantId();
        Account portfolio = systemAccount(tenantId, AccountType.PORTFOLIO);
        LedgerEntry in = newEntry(tenantId, LedgerEntryType.COLLECTION, balanceAccount(from), portfolio, amountCents, date);
        in.setVehicle(fromVehicle);
        in.setDescription(inDescription);
        LedgerEntry out = newEntry(tenantId, LedgerEntryType.PAYMENT, portfolio, balanceAccount(to), amountCents, date);
        out.setVehicle(toVehicle);
        out.setDescription(outDescription);
        return new Endorsement(entryRepository.save(in), entryRepository.save(out));
    }

    @Override
    @Transactional
    public void reverse(UUID entryId) {
        reverseAndGet(entryId);
    }

    @Override
    @Transactional
    public LedgerEntry reverseAndGet(UUID entryId) {
        return writeReversal(reversible(entryId));
    }

    @Override
    @Transactional
    public void reverseVehicleSales(UUID vehicleId) {
        List<LedgerEntry> sales = entryRepository.findByVehicle_IdAndType(vehicleId, LedgerEntryType.VEHICLE_SALE).stream()
                .filter(e -> e.getCorrectedEntryId() == null)
                .toList();
        if (sales.isEmpty()) return;
        Set<UUID> corrected = new HashSet<>(entryRepository.correctedIds(sales.stream().map(LedgerEntry::getId).toList()));
        sales.stream().filter(e -> !corrected.contains(e.getId())).forEach(this::writeReversal);
    }

    /** Tersi yazilabilecek hareket: bu galerinin, kendisi duzeltme degil, daha once duzeltilmemis. */
    private LedgerEntry reversible(UUID entryId) {
        // Satir kilidi: ayni hareket iki istekte birden terslenmesin (ikincisi bekler, sonra "zaten duzeltildi" alir)
        LedgerEntry original = entryRepository.lockById(entryId).orElseThrow(RecordNotFoundException::new);
        if (!original.getTenantId().equals(CurrentUser.tenantId())) throw new SourceNotBelongToTenantException();
        if (original.getCorrectedEntryId() != null) throw new CorrectionNotCorrectableException();
        if (entryRepository.existsByCorrectedEntryId(original.getId())) throw new EntryAlreadyCorrectedException();
        return original;
    }

    /** Kisinin carisi (BALANCE); yoksa ilk ihtiyacta acilir. */
    private Account balanceAccount(Contact contact) {
        return accountRepository.findFirstByTenantIdAndTypeAndContactId(contact.getTenantId(), AccountType.BALANCE, contact.getId())
                .orElseGet(() -> {
                    Account a = new Account();
                    a.setTenantId(contact.getTenantId());
                    a.setType(AccountType.BALANCE);
                    a.setContactId(contact.getId());
                    a.setName(contact.getName());
                    return accountRepository.save(a);
                });
    }

    /** Kullanicinin carisi (konsinye sahibi; V22). Yoksa ilk ihtiyacta acilir. */
    /** Cepten odenen dukkan gideri icin dukkan sahibinin sermaye hesabi: istegi yapan dukkan sahibiyse o, degilse havuzun sahibi. */
    private Account ownerCapitalAccount(UUID tenantId) {
        PanelUser me = panelUserRepository.findById(CurrentUser.principal().userId()).orElseThrow(RecordNotFoundException::new);
        PanelUser owner = me.isOwner() ? me : panelUserRepository.findPoolOwner(tenantId).orElseThrow(InvalidAccountException::new);
        Account found = userAccount(tenantId, owner.getId(), AccountType.CAPITAL);
        if (found != null) return found;
        Account a = new Account();
        a.setTenantId(tenantId);
        a.setType(AccountType.CAPITAL);
        a.setUserId(owner.getId());
        a.setName(owner.getFullName());
        return accountRepository.save(a);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LedgerEntryResponse> expenses(LocalDate from, LocalDate to) {
        UUID tenantId = CurrentUser.tenantId();
        List<LedgerEntry> list = entryRepository.byTypes(tenantId, List.of(LedgerEntryType.VEHICLE_EXPENSE, LedgerEntryType.GENERAL_EXPENSE), from, to);
        if (CurrentUser.isInvestor()) {
            // Sermayedar: sadece sahibi oldugu (tek ya da ortak) araclarin masraflari; dukkan giderleri haric
            UUID me = CurrentUser.principal().userId();
            Map<UUID, List<UUID>> owners = coOwnershipService.vehicleUsers(tenantId,
                    list.stream().filter(e -> e.getVehicle() != null).map(e -> e.getVehicle().getId()).distinct().toList());
            list = list.stream().filter(e -> e.getVehicle() != null && owners.getOrDefault(e.getVehicle().getId(), List.of()).contains(me)).toList();
        }
        return toResponse(list);
    }

    /** Kullanicinin sermaye hesabi; yoksa acilir (sermayesi 0 ile). */
    private Account userCapitalAccount(PanelUser user) {
        Account found = userAccount(user.getTenant().getId(), user.getId(), AccountType.CAPITAL);
        if (found != null) return found;
        Account a = new Account();
        a.setTenantId(user.getTenant().getId());
        a.setType(AccountType.CAPITAL);
        a.setUserId(user.getId());
        a.setName(user.getFullName());
        return accountRepository.save(a);
    }

    private Account userBalanceAccount(PanelUser user) {
        Account found = userAccount(user.getTenant().getId(), user.getId(), AccountType.BALANCE);
        if (found != null) return found;
        Account a = new Account();
        a.setTenantId(user.getTenant().getId());
        a.setType(AccountType.BALANCE);
        a.setUserId(user.getId());
        a.setName(user.getFullName());
        return accountRepository.save(a);
    }

    private Account userAccount(UUID tenantId, UUID userId, AccountType type) {
        return accountRepository.findFirstByTenantIdAndTypeAndUserId(tenantId, type, userId).orElse(null);
    }

    // ------------------------------------------------------------------ kategoriler

    @Override
    @Transactional(readOnly = true)
    public List<CategoryResponse> categories(ExpenseRoot root) {
        UUID tenantId = CurrentUser.tenantId();
        Map<UUID, Long> usage = new HashMap<>();
        for (Object[] row : entryRepository.categoryUsage(tenantId)) {
            usage.put((UUID) row[0], ((Number) row[1]).longValue());
        }
        return categoryRepository.findByTenantIdAndRootAndArchivedFalse(tenantId, root).stream()
                .map(c -> new CategoryResponse(c.getId(), c.getName(), c.getRoot(), c.getParentId(), usage.getOrDefault(c.getId(), 0L)))
                .sorted(Comparator.comparingLong(CategoryResponse::usage).reversed()
                        .thenComparing(CategoryResponse::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    // ------------------------------------------------------------------ arac

    @Override
    @Transactional(readOnly = true)
    public VehicleCost vehicleCost(UUID vehicleId) {
        Vehicle vehicle = getVehicle(vehicleId);
        List<LedgerEntry> entries = entryRepository.vehicleEntries(vehicle.getId());

        // Araca bagli masraflar gittikleri hesaba gore: aracin maliyeti (VEHICLE), galerinin genel gideri (EXPENSE, eski
        // konsinye kaydi) ya da sahibine ait (konsinye: eski kayitta carisine BALANCE, Kasim 2026'dan beri sermayesinden CAPITAL).
        // Duzeltmeler ters yonde oldugu icin kendiliginden duser.
        long vehicleExpense = 0, absorbed = 0, charged = 0, income = 0;
        for (LedgerEntry e : entries) {
            if (e.getType() == LedgerEntryType.OTHER_INCOME) income -= signed(e, AccountType.INCOME);
            if (e.getType() != LedgerEntryType.VEHICLE_EXPENSE) continue;
            if (touches(e, AccountType.VEHICLE)) vehicleExpense += signed(e, AccountType.VEHICLE);
            else if (touches(e, AccountType.EXPENSE)) absorbed += signed(e, AccountType.EXPENSE);
            else if (touches(e, AccountType.BALANCE)) charged += signed(e, AccountType.BALANCE);
            else if (touches(e, AccountType.CAPITAL)) charged += signed(e, AccountType.CAPITAL);
        }
        boolean purchaseInLedger = activePurchase(vehicle.getId()) != null;
        boolean consignment = vehicle.getOwnership() == Ownership.CONSIGNMENT;
        boolean sold = vehicle.getStatus() != VehicleStatus.IN_STOCK && vehicle.getSalePriceCents() != null;
        Long sale = vehicle.getSalePriceCents();

        // Alis her zaman aracin gercek alis bedelinden: alis deftere yazilmamis olsa da maliyet dogru kalir. Konsinyede sahibinin
        // alis bedeli (girildiyse); konsinye kari = komisyon - galerinin ustlendigi (eski) masraf.
        long purchase = vehicle.getActualPurchaseCents() == null ? 0 : vehicle.getActualPurchaseCents();
        long expense = consignment ? absorbed : vehicleExpense;
        long total = purchase + expense;
        Long commission = consignment ? ConsignmentMath.commission(vehicle, sale) : null;
        Long profit = !sold ? null : (consignment ? (commission == null ? 0 : commission) - expense : sale - total) + income;
        Long payout = consignment && sold && commission != null ? sale - commission : null;

        // Ortak arac: sahipler, katkilari, satildiysa kar paylari (dukkan payi dusulmus) ve alacaklari
        List<ShareResponse> shares = coOwnershipService.owners(vehicle);
        CoOwnershipService.ConsignmentShare share = consignment ? coOwnershipService.consignmentShare(vehicle) : null;
        Long collected = share == null ? null : share.collectedCents();
        return new VehicleCost(vehicle.getId(), vehicle.getOwnership(), purchase, purchaseInLedger, expense, total, sale, profit,
                commission, payout, consignment ? charged : 0, collected, shares, toResponse(entries), income);
    }

    // ------------------------------------------------------------------ cepten masraf (konsinye, V26)

    @Override
    @Transactional(readOnly = true)
    public List<PocketExpenseResponse> pocketExpenses(UUID vehicleId) {
        Vehicle vehicle = getVehicle(vehicleId);
        List<VehiclePocketExpense> list =
                pocketExpenseRepository.findByVehicleIdOrderByExpenseDateDescCreatedAtDesc(vehicle.getId());
        Map<UUID, String> names = new HashMap<>();
        categoryRepository.findAllById(list.stream().map(VehiclePocketExpense::getCategoryId)
                .filter(Objects::nonNull).distinct().toList()).forEach(c -> names.put(c.getId(), c.getName()));
        return list.stream().map(p -> toPocketResponse(p, names.get(p.getCategoryId()))).toList();
    }

    @Override
    @Transactional
    public PocketExpenseResponse addPocketExpense(ExpenseRequest r) {
        if (r.vehicleId() == null) throw new PocketExpenseNotAllowedException();
        Vehicle vehicle = getVehicle(r.vehicleId());
        if (vehicle.getOwnership() != Ownership.CONSIGNMENT) throw new PocketExpenseNotAllowedException();
        ExpenseCategory category = findOrCreateCategory(vehicle.getTenantId(), ExpenseRoot.VEHICLE, r.categoryId(), r.categoryName(),
                r.parentCategoryId());
        VehiclePocketExpense p = new VehiclePocketExpense();
        p.setTenantId(vehicle.getTenantId());
        p.setVehicleId(vehicle.getId());
        p.setExpenseDate(r.date());
        p.setAmountCents(r.amountCents());
        p.setCategoryId(category.getId());
        p.setDescription(blankToNull(r.description()));
        p.setCreatedById(CurrentUser.principal().userId());
        return toPocketResponse(pocketExpenseRepository.save(p), category.getName());
    }

    @Override
    @Transactional(readOnly = true)
    public UUID pocketExpenseVehicleId(UUID id) {
        return getPocketExpense(id).getVehicleId();
    }

    @Override
    @Transactional
    public UUID deletePocketExpense(UUID id) {
        VehiclePocketExpense p = getPocketExpense(id);
        pocketExpenseRepository.delete(p);
        return p.getVehicleId();
    }

    private VehiclePocketExpense getPocketExpense(UUID id) {
        VehiclePocketExpense p = pocketExpenseRepository.findById(id).orElseThrow(RecordNotFoundException::new);
        if (!p.getTenantId().equals(CurrentUser.tenantId())) throw new SourceNotBelongToTenantException();
        return p;
    }

    private static PocketExpenseResponse toPocketResponse(VehiclePocketExpense p,
                                                                                     String categoryName) {
        return new PocketExpenseResponse(p.getId(), p.getVehicleId(), p.getExpenseDate(),
                p.getAmountCents(), p.getCategoryId(), categoryName, p.getDescription());
    }

    private static boolean touches(LedgerEntry e, AccountType type) {
        return e.getTargetAccount().getType() == type || e.getSourceAccount().getType() == type;
    }

    /** Hesaba giren arti, cikan eksi. */
    private static long signed(LedgerEntry e, AccountType type) {
        return e.getTargetAccount().getType() == type ? e.getAmountCents() : -e.getAmountCents();
    }

    // ------------------------------------------------------------------ konsinye

    @Override
    @Transactional
    public void syncConsignmentSettlement(Vehicle vehicle) {
        // Konsinye satista sahibine borc yazilmaz: tahsil edildikce sahibinin sermayesine (CoOwnershipService)
        if (vehicle.getOwnership() == Ownership.CONSIGNMENT && vehicle.getStatus() != VehicleStatus.IN_STOCK
                && vehicle.getSalePriceCents() != null) {
            Long commission = ConsignmentMath.commission(vehicle, vehicle.getSalePriceCents());
            if (commission == null || commission > vehicle.getSalePriceCents()) throw new CommissionExceedsSaleException();
        }
        coOwnershipService.resyncProfitShares(vehicle);
    }

    @Override
    @Transactional
    public LedgerEntryResponse payUser(UUID userId, ContactPaymentRequest r) {
        UUID tenantId = CurrentUser.tenantId();
        PanelUser user = panelUserRepository.findById(userId).orElseThrow(RecordNotFoundException::new);
        if (user.getTenant() == null || !user.getTenant().getId().equals(tenantId)) throw new SourceNotBelongToTenantException();
        Account money = getMoneyAccount(r.accountId());
        LedgerEntry e = newEntry(tenantId, LedgerEntryType.PAYMENT, money, userBalanceAccount(user), r.amountCents(), r.date());
        String description = blankToNull(r.description());
        e.setDescription(description == null ? "Ödeme" : description);
        return toResponse(entryRepository.save(e), false);
    }

    @Override
    @Transactional
    public LedgerEntryResponse payContact(UUID contactId, ContactPaymentRequest r) {
        UUID tenantId = CurrentUser.tenantId();
        Contact contact = contactRepository.findById(contactId).orElseThrow(RecordNotFoundException::new);
        if (!contact.getTenantId().equals(tenantId)) throw new SourceNotBelongToTenantException();
        Account money = getMoneyAccount(r.accountId());
        LedgerEntry e = newEntry(tenantId, LedgerEntryType.PAYMENT, money, balanceAccount(contact), r.amountCents(), r.date());
        String description = blankToNull(r.description());
        e.setDescription(description == null ? "Ödeme" : description);
        return toResponse(entryRepository.save(e), false);
    }

    // ------------------------------------------------------------------ kasa islemleri

    @Override
    @Transactional
    public LedgerEntryResponse transfer(CapitalRequests.Transfer r) {
        Account from = getMoneyAccount(r.fromAccountId());
        Account to = getMoneyAccount(r.toAccountId());
        if (from.getId().equals(to.getId())) throw new SameAccountException();
        // Kimin parasi: sermayedar sadece kendi parasini tasir; dukkan sahibi kendi parasini (bos) ya da bir sermayedarinkini
        UUID holder = CurrentUser.isInvestor() ? CurrentUser.principal().userId() : r.holderUserId();
        PanelUser holderUser = null;
        if (holder != null) {
            holderUser = panelUserRepository.findById(holder).orElseThrow(RecordNotFoundException::new);
            if (holderUser.getTenant() == null || !holderUser.getTenant().getId().equals(from.getTenantId())) {
                throw new SourceNotBelongToTenantException();
            }
            if (holderUser.isOwner()) holder = null;   // dukkan sahibinin parasi: eskisi gibi
            else if (!holderUser.isCapitalHolder()) throw new NotAPartnerException();
            else if (netWorthService.heldIn(from.getId(), holder) < r.amountCents()) throw new HolderTransferExceededException();
        }
        LedgerEntry e = newEntry(from.getTenantId(), LedgerEntryType.TRANSFER, from, to, r.amountCents(), r.date());
        e.setTransferHolderId(holder);
        String description = blankToNull(r.description());
        e.setDescription(description == null ? (holder == null ? "Virman" : "Virman: " + holderUser.getFullName()) : description);
        return toResponse(entryRepository.save(e), false);
    }

    @Override
    @Transactional
    public LedgerEntryResponse openingBalance(CapitalRequests.Opening r) {
        if ((r.accountId() == null) == (r.contactId() == null)) throw new InvalidAccountException();
        UUID tenantId = CurrentUser.tenantId();
        Account opening = systemAccount(tenantId, AccountType.OPENING);

        Account account;
        boolean intoAccount;   // true: OPENING -> hesap (hesabin bakiyesi artar)
        if (r.accountId() != null) {
            account = getMoneyAccount(r.accountId());
            intoAccount = true;
        } else {
            Contact contact = contactRepository.findById(r.contactId()).orElseThrow(RecordNotFoundException::new);
            if (!contact.getTenantId().equals(tenantId)) throw new SourceNotBelongToTenantException();
            if (r.side() == null) throw new InvalidAccountException();
            account = balanceAccount(contact);
            intoAccount = r.side() == CapitalRequests.OpeningSide.RECEIVABLE;
        }
        // Gecmis senet / cek planlarinin acilis hareketleri sayilmaz (kisiye ayrica acilis bakiyesi girilebilir)
        if (activeEntries(entryRepository.byTypeTouching(LedgerEntryType.OPENING_BALANCE, account.getId())).stream()
                .anyMatch(e -> !planRepository.existsByOpeningEntryId(e.getId()))) {
            throw new OpeningBalanceExistsException();
        }
        LedgerEntry e = intoAccount
                ? newEntry(tenantId, LedgerEntryType.OPENING_BALANCE, opening, account, r.amountCents(), r.date())
                : newEntry(tenantId, LedgerEntryType.OPENING_BALANCE, account, opening, r.amountCents(), r.date());
        e.setDescription("Açılış bakiyesi");
        return toResponse(entryRepository.save(e), false);
    }

    @Override
    @Transactional
    public void syncVehiclePurchase(Vehicle vehicle, UUID purchaseAccountId) {
        // Dukkan sahibinin cebinden odedigi kisim kasadan / bankadan cikmaz (ayri hareket, syncPocketPurchase)
        long amount = (vehicle.getActualPurchaseCents() == null ? 0 : vehicle.getActualPurchaseCents()) - vehicle.getPurchasePocketCents();
        boolean shouldWrite = purchaseAccountId != null && amount > 0;
        LedgerEntry active = activeVehiclePurchases(vehicle.getId()).stream()
                .filter(e -> !e.getId().equals(vehicle.getPurchasePocketEntryId())).findFirst().orElse(null);

        if (active != null && shouldWrite
                && active.getSourceAccount().getId().equals(purchaseAccountId)
                && active.getAmountCents() == amount
                && active.getEntryDate().equals(vehicle.getPurchaseDate())) {
            return;   // degisiklik yok
        }
        if (active == null && !shouldWrite) return;

        Account source = shouldWrite ? getMoneyAccount(purchaseAccountId) : null;
        if (active != null) writeReversal(active);
        if (shouldWrite) {
            LedgerEntry e = newEntry(vehicle.getTenantId(), LedgerEntryType.VEHICLE_PURCHASE, source, vehicleAccount(vehicle),
                    amount, vehicle.getPurchaseDate());
            e.setVehicle(vehicle);
            e.setDescription("Araç alışı");
            entryRepository.save(e);
        }
    }

    @Override
    @Transactional
    public void syncPocketPurchase(Vehicle vehicle, UUID capitalAccountId) {
        long amount = vehicle.getPurchasePocketCents();
        UUID existing = vehicle.getPurchasePocketEntryId();
        LedgerEntry active = existing == null ? null : activeVehiclePurchases(vehicle.getId()).stream()
                .filter(e -> e.getId().equals(existing)).findFirst().orElse(null);
        if (active != null && amount > 0 && active.getAmountCents() == amount && active.getEntryDate().equals(vehicle.getPurchaseDate())
                && active.getSourceAccount().getId().equals(capitalAccountId)) {
            return;   // degisiklik yok
        }
        if (active != null) writeReversal(active);
        vehicle.setPurchasePocketEntryId(null);
        if (amount <= 0) return;
        Account capital = getAccount(capitalAccountId);
        if (capital.getType() != AccountType.CAPITAL) throw new InvalidAccountException();
        LedgerEntry e = newEntry(vehicle.getTenantId(), LedgerEntryType.VEHICLE_PURCHASE, capital, vehicleAccount(vehicle),
                amount, vehicle.getPurchaseDate());
        e.setVehicle(vehicle);
        e.setDescription("Araç alışı (cepten)");
        vehicle.setPurchasePocketEntryId(entryRepository.save(e).getId());
    }

    @Override
    @Transactional(readOnly = true)
    public UUID pocketCapitalAccountId(Vehicle vehicle) {
        UUID id = vehicle.getPurchasePocketEntryId();
        return id == null ? null : entryRepository.findById(id).map(e -> e.getSourceAccount().getId()).orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public UUID purchaseAccountId(UUID vehicleId) {
        if (vehicleId == null) return null;
        // Sadece pesin alis (kasa / bankadan); planli alis saticinin carisinden yazilir, hesap secimi yoktur.
        return activeVehiclePurchases(vehicleId).stream()
                .filter(e -> e.getSourceAccount().getType().isMoneyAccount())
                .map(e -> e.getSourceAccount().getId())
                .findFirst().orElse(null);
    }

    @Override
    @Transactional
    public LedgerEntry writePlannedPurchase(Vehicle vehicle, Contact payee, long amountCents, LocalDate date) {
        LedgerEntry e = newEntry(vehicle.getTenantId(), LedgerEntryType.VEHICLE_PURCHASE, balanceAccount(payee),
                vehicleAccount(vehicle), amountCents, date);
        e.setVehicle(vehicle);
        e.setDescription("Planlı alış");
        return entryRepository.save(e);
    }

    @Override
    @Transactional
    public void reverseVehiclePurchases(UUID vehicleId) {
        activeVehiclePurchases(vehicleId).forEach(this::writeReversal);
    }

    @Override
    @Transactional
    public void reverseVehicleEntries(UUID vehicleId) {
        activeEntries(entryRepository.findByVehicle_Id(vehicleId)).forEach(this::writeReversal);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LedgerEntry> activeVehiclePurchases(UUID vehicleId) {
        return activeVehicleEntries(vehicleId, LedgerEntryType.VEHICLE_PURCHASE);
    }

    /** Aracin bu turdeki gecerli hareketleri: duzeltme olmayan ve duzeltilmemis olanlar. */
    private List<LedgerEntry> activeVehicleEntries(UUID vehicleId, LedgerEntryType type) {
        return activeEntries(entryRepository.findByVehicle_IdAndType(vehicleId, type));
    }

    /** Gecerli hareketler: kendisi duzeltme olmayan ve duzeltilmemis olanlar. */
    private List<LedgerEntry> activeEntries(List<LedgerEntry> entries) {
        List<LedgerEntry> list = entries.stream()
                .filter(e -> e.getCorrectedEntryId() == null)
                .toList();
        if (list.isEmpty()) return List.of();
        Set<UUID> corrected = new HashSet<>(entryRepository.correctedIds(list.stream().map(LedgerEntry::getId).toList()));
        return list.stream().filter(e -> !corrected.contains(e.getId())).toList();
    }

    // ------------------------------------------------------------------ yardimcilar

    /** Duzeltilmemis ilk VEHICLE_PURCHASE hareketi (pesin alista tektir). */
    private LedgerEntry activePurchase(UUID vehicleId) {
        return activeVehiclePurchases(vehicleId).stream().findFirst().orElse(null);
    }

    private LedgerEntry writeReversal(LedgerEntry original) {
        LedgerEntry reversal = newEntry(original.getTenantId(), original.getType(), original.getTargetAccount(),
                original.getSourceAccount(), original.getAmountCents(), original.getEntryDate());   // ayni tarih: donem toplamlari sifirlanir
        reversal.setVehicle(original.getVehicle());
        reversal.setCategory(original.getCategory());
        reversal.setDescription("Düzeltme" + (original.getDescription() == null ? "" : ": " + original.getDescription()));
        reversal.setCorrectedEntryId(original.getId());
        reversal.setTransferHolderId(original.getTransferHolderId());   // sermayedarin transferi terslenince payi geri doner
        reversal.setLoanAccountId(original.getLoanAccountId());         // borc terslenince paylar ayni hesapta geri doner
        return entryRepository.save(reversal);
    }

    private LedgerEntry newEntry(UUID tenantId, LedgerEntryType type, Account source, Account target, long amount, LocalDate date) {
        LedgerEntry e = new LedgerEntry();
        e.setTenantId(tenantId);
        e.setType(type);
        e.setSourceAccount(source);
        e.setTargetAccount(target);
        e.setAmountCents(amount);
        e.setEntryDate(date);
        e.setCreatedBy(panelUserRepository.getReferenceById(CurrentUser.principal().userId()));
        return e;
    }

    private Map<UUID, Long> balances(UUID tenantId) {
        Map<UUID, Long> result = new HashMap<>();
        for (Object[] s : entryRepository.incomingTotals(tenantId)) result.merge((UUID) s[0], ((Number) s[1]).longValue(), Long::sum);
        for (Object[] s : entryRepository.outgoingTotals(tenantId)) result.merge((UUID) s[0], -((Number) s[1]).longValue(), Long::sum);
        return result;
    }

    private Account systemAccount(UUID tenantId, AccountType type) {
        return accountRepository.findFirstByTenantIdAndType(tenantId, type).orElseGet(() -> {
            Account a = new Account();
            a.setTenantId(tenantId);
            a.setType(type);
            a.setName(switch (type) {
                case CASH -> "Kasa";
                case EXPENSE -> "Genel giderler";
                case OPENING -> "Açılış bakiyeleri";
                case PORTFOLIO -> "Çek / senet portföyü";
                case TRADE -> "Takas";
                default -> "Gelirler";
            });
            return accountRepository.save(a);
        });
    }

    private Account vehicleAccount(Vehicle vehicle) {
        return accountRepository.findByVehicleId(vehicle.getId()).orElseGet(() -> {
            Account a = new Account();
            a.setTenantId(vehicle.getTenantId());
            a.setType(AccountType.VEHICLE);
            a.setVehicleId(vehicle.getId());
            a.setName("Araç " + vehicle.getPlate());
            return accountRepository.save(a);
        });
    }

    private Account getAccount(UUID id) {
        Account a = accountRepository.findById(id).orElseThrow(RecordNotFoundException::new);
        if (!a.getTenantId().equals(CurrentUser.tenantId())) throw new SourceNotBelongToTenantException();
        return a;
    }

    private Account getMoneyAccount(UUID id) {
        Account a = getAccount(id);
        if (!a.getType().isMoneyAccount()) throw new InvalidAccountException();
        // Kaldirilan (arsivlenen) bankaya islem yazilmaz. Sonradan bir duzeltmeyle parasi olduysa listede yine gorunur ve parasi
        // bitene kadar normal hesap gibi kullanilir (yoksa para hesapta kilitli kalirdi); bakiye 0'a inince yine gizlenir.
        if (a.isClosed() && entryRepository.accountBalance(a.getId()) == 0) throw new ClosedAccountException(a.getName());
        return a;
    }

    private Vehicle getVehicle(UUID id) {
        Vehicle vehicle = vehicleRepository.findById(id).orElseThrow(RecordNotFoundException::new);
        if (!vehicle.getTenantId().equals(CurrentUser.tenantId())) throw new SourceNotBelongToTenantException();
        if (vehicle.getStatus() == VehicleStatus.REMOVED) throw new RecordNotFoundException();   // kaldirilan araca masraf yazilmaz
        return vehicle;
    }

    private ExpenseCategory findOrCreateCategory(UUID tenantId, ExpenseRoot root, UUID categoryId, String name, UUID parentId) {
        if (categoryId != null) return getCategory(categoryId, tenantId, root);

        String clean = blankToNull(name);
        if (clean == null) throw new InvalidCategoryException();
        ExpenseCategory parent = parentId == null ? null : getCategory(parentId, tenantId, root);
        if (parent != null && depth(parent) >= CATEGORY_MAX_DEPTH) throw new CategoryDepthLimitException();

        return (parent == null
                ? categoryRepository.findFirstByTenantIdAndRootAndParentIdIsNullAndNameIgnoreCase(tenantId, root, clean)
                : categoryRepository.findFirstByTenantIdAndRootAndParentIdAndNameIgnoreCase(tenantId, root, parent.getId(), clean))
                .orElseGet(() -> {
                    ExpenseCategory c = new ExpenseCategory();
                    c.setTenantId(tenantId);
                    c.setRoot(root);
                    c.setParentId(parent == null ? null : parent.getId());
                    c.setName(capitalize(clean));
                    return categoryRepository.save(c);
                });
    }

    private ExpenseCategory getCategory(UUID id, UUID tenantId, ExpenseRoot root) {
        ExpenseCategory c = categoryRepository.findById(id).orElseThrow(RecordNotFoundException::new);
        if (!c.getTenantId().equals(tenantId)) throw new SourceNotBelongToTenantException();
        if (c.getRoot() != root) throw new InvalidCategoryException();
        return c;
    }

    /** Kok seviyedeki kategori 1. */
    private int depth(ExpenseCategory c) {
        int depth = 1;
        UUID parentId = c.getParentId();
        while (parentId != null && depth <= CATEGORY_MAX_DEPTH) {
            depth++;
            parentId = categoryRepository.findById(parentId).map(ExpenseCategory::getParentId).orElse(null);
        }
        return depth;
    }

    private List<LedgerEntryResponse> toResponse(List<LedgerEntry> list) {
        if (list.isEmpty()) return List.of();
        Set<UUID> corrected = new HashSet<>(entryRepository.correctedIds(list.stream().map(LedgerEntry::getId).toList()));
        UUID tenantId = list.getFirst().getTenantId();
        Map<UUID, List<UUID>> owners = coOwnershipService.vehicleUsers(tenantId,
                list.stream().filter(e -> e.getVehicle() != null).map(e -> e.getVehicle().getId()).distinct().toList());
        Map<UUID, Map<UUID, Long>> shares = coOwnershipService.moneyEntryShares(tenantId);
        UUID pool = coOwnershipService.poolOwnerId(tenantId);
        // Sermayedar kasa / banka bakiyesi gormez
        boolean balances = !CurrentUser.isInvestor();
        return list.stream().map(e -> {
            LedgerEntryResponse r = toResponse(e, corrected.contains(e.getId()));
            java.util.LinkedHashSet<UUID> users = new java.util.LinkedHashSet<>();
            if (e.getSourceAccount().getUserId() != null) users.add(e.getSourceAccount().getUserId());
            if (e.getTargetAccount().getUserId() != null) users.add(e.getTargetAccount().getUserId());
            if (e.getTransferHolderId() != null) users.add(e.getTransferHolderId());
            if (e.getVehicle() != null) users.addAll(owners.getOrDefault(e.getVehicle().getId(), List.of()));
            UUID original = e.getCorrectedEntryId() != null ? e.getCorrectedEntryId() : e.getId();
            users.addAll(shares.getOrDefault(original, Map.of()).keySet());
            if (users.isEmpty() && pool != null) users.add(pool);
            return new LedgerEntryResponse(r.id(), r.date(), r.type(), r.source(), r.target(), r.amountCents(), r.vehicle(), r.category(),
                    r.description(), r.correctedEntryId(), r.corrected(), r.createdBy(), r.createdAt(), List.copyOf(users),
                    balances ? e.getSourceBalanceAfterCents() : null, balances ? e.getTargetBalanceAfterCents() : null);
        }).toList();
    }

    /** Sermaye islemleri de (CapitalServiceImpl) ayni cevap bicimini kullanir. */
    static LedgerEntryResponse toResponse(LedgerEntry e, boolean corrected) {
        Vehicle v = e.getVehicle();
        return new LedgerEntryResponse(e.getId(), e.getEntryDate(), e.getType(),
                accountSummary(e.getSourceAccount()), accountSummary(e.getTargetAccount()), e.getAmountCents(),
                v == null ? null : new VehicleRef(v.getId(), v.getPlate(), v.getMake(), v.getModel()),
                e.getCategory() == null ? null : e.getCategory().getName(),
                e.getDescription(), e.getCorrectedEntryId(), corrected,
                e.getCreatedBy() == null ? null : e.getCreatedBy().getFullName(),
                e.getCreatedAt());
    }

    private static AccountSummary accountSummary(Account a) {
        return new AccountSummary(a.getId(), a.getType(), a.getName(), a.getUserId());
    }

    /** "kaporta" -> "Kaporta", "ışık" -> "Işık" (Turkce buyuk harf). */
    static String capitalize(String s) {
        return s.substring(0, 1).toUpperCase(TURKISH) + s.substring(1);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
