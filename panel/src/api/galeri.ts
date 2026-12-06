import { apiFetch, publicFetch } from "./client";
import type {
  LoanBalance,
  TradeRequest,
  TradeResponse,
  LoanRequest,
  HoldingsResponse,
  NetWorthResponse, AccountResponse, BodyPart, CategoryResponse, ContactRequest, ContactResponse, DashboardResponse, ExpenseRequest, ExpenseRoot,
  YearlyTrades, PaymentPlanResponse, OpenItemsRequest, BasketSaleRequest, InstallmentResponse, InstallmentStatus, PlanDirection, ContactStatement,
  LedgerEntryResponse, MonthlyTrades, PocketExpenseResponse, PartCondition, SaleRequest, StaffSummary, VehicleCost, VehicleDetail,
  VehicleDetailAdmin, VehicleRequest, VehicleStatus, VehicleSummary, UserResponse, UserRole, ContactPaymentRequest,
  IncomeRequest, ShowroomListing, ShowroomSettings, PublicGallery, PublicVehicle,
  CapitalMovementRequest, CapitalBase, CapitalTransferRequest, Holder, OpeningBalanceRequest, Partner, PeriodProfit, ProfitAllocationRequest, TransferRequest, CatalogItem,
} from "../shared/types";

const json = (body: unknown, method = "POST"): RequestInit => ({ method, body: JSON.stringify(body) });

export const api = {
  // Musteri vitrini (yonetici)
  listing: (vehicleId: string) => apiFetch<ShowroomListing>(`/api/vehicles/${vehicleId}/listing`),
  updateListing: (vehicleId: string, request: { showInShowroom: boolean; listingPriceCents: number | null; listingDescription: string | null }) =>
    apiFetch<ShowroomListing>(`/api/vehicles/${vehicleId}/listing`, json(request, "PUT")),
  addPhoto: (vehicleId: string, file: Blob) => {
    const body = new FormData();
    body.append("file", file, "foto.jpg");
    return apiFetch<ShowroomListing>(`/api/vehicles/${vehicleId}/photos`, { method: "POST", body });
  },
  deletePhoto: (vehicleId: string, photoId: string) =>
    apiFetch<ShowroomListing>(`/api/vehicles/${vehicleId}/photos/${photoId}`, { method: "DELETE" }),
  reorderPhotos: (vehicleId: string, photoIds: string[]) =>
    apiFetch<ShowroomListing>(`/api/vehicles/${vehicleId}/photos/order`, json({ photoIds }, "PUT")),
  showroomSettings: () => apiFetch<ShowroomSettings>("/api/settings/showroom"),
  uploadLogo: (file: Blob) => {
    const body = new FormData();
    body.append("file", file, "logo.png");
    return apiFetch<ShowroomSettings>("/api/settings/showroom/logo", { method: "POST", body });
  },
  deleteLogo: () => apiFetch<ShowroomSettings>("/api/settings/showroom/logo", { method: "DELETE" }),
  uploadFooterBanner: (file: Blob) => {
    const body = new FormData();
    body.append("file", file, "banner.png");
    return apiFetch<ShowroomSettings>("/api/settings/showroom/footer-banner", { method: "POST", body });
  },
  deleteFooterBanner: () => apiFetch<ShowroomSettings>("/api/settings/showroom/footer-banner", { method: "DELETE" }),
  uploadContactCard: (file: Blob) => {
    const body = new FormData();
    body.append("file", file, "contact-card.png");
    return apiFetch<ShowroomSettings>("/api/settings/showroom/contact-card", { method: "POST", body });
  },
  deleteContactCard: () => apiFetch<ShowroomSettings>("/api/settings/showroom/contact-card", { method: "DELETE" }),
  // Telefon ve adres birlikte gonderilir (bos gelen silinir)
  updateShowroomSettings: (phone: string | null, address: string | null, dealerLicenseNo: string | null) =>
    apiFetch<ShowroomSettings>("/api/settings/showroom", json({ phone, address, dealerLicenseNo }, "PUT")),
  // Herkese acik vitrin (giris yok)
  publicGallery: (slug: string) => publicFetch<PublicGallery>(`/api/public/showroom/${encodeURIComponent(slug)}`),
  publicVehicle: (slug: string, id: string) => publicFetch<PublicVehicle>(`/api/public/showroom/${encodeURIComponent(slug)}/vehicles/${id}`),
  reminderSettings: () => apiFetch<{ time: string }>("/api/settings/reminder"),
  updateReminderSettings: (time: string) => apiFetch<{ time: string }>("/api/settings/reminder", json({ time }, "PUT")),
  testPush: () => apiFetch<void>("/api/push/test", json({})),
  me: () => apiFetch<{ userId: string; role: string; canTrade: boolean; canAddExpense: boolean }>("/api/auth/me"),
  netWorth: () => apiFetch<NetWorthResponse>("/api/net-worth"),
  vehicles: (q: string, status: VehicleStatus | null) => {
    const p = new URLSearchParams();
    if (q.trim()) p.set("q", q.trim());
    if (status) p.set("status", status);
    return apiFetch<VehicleSummary[]>(`/api/vehicles?${p}`);
  },
  vehicle: (id: string) => apiFetch<VehicleDetail | VehicleDetailAdmin>(`/api/vehicles/${id}`),
  // Donanim listesinin tamami (yonetici ve arac giren calisan); temizlenmis liste doner
  updateEquipment: (id: string, items: string[]) => apiFetch<string[]>(`/api/vehicles/${id}/equipment`, json({ items }, "PUT")),
  // Calisana (STAFF) tutarsiz VehicleDetail doner
  addVehicle: (request: VehicleRequest) => apiFetch<VehicleDetailAdmin | VehicleDetail>("/api/vehicles", json(request)),
  updateVehicle: (id: string, request: VehicleRequest) => apiFetch<VehicleDetailAdmin>(`/api/vehicles/${id}`, json(request, "PUT")),
  updateParts: (id: string, parts: Partial<Record<BodyPart, PartCondition>>) =>
    apiFetch<VehicleDetailAdmin>(`/api/vehicles/${id}/parts`, json({ parts }, "PUT")),
  sell: (id: string, request: SaleRequest) => apiFetch<VehicleDetailAdmin | VehicleDetail>(`/api/vehicles/${id}/sale`, json(request)),
  sellBasket: (request: BasketSaleRequest) => apiFetch<VehicleDetailAdmin>("/api/vehicles/basket-sale", json(request)),
  removeVehicle: (id: string) => apiFetch<void>(`/api/vehicles/${id}`, { method: "DELETE" }),
  undoSale: (id: string) => apiFetch<VehicleDetailAdmin>(`/api/vehicles/${id}/sale`, { method: "DELETE" }),
  // Takas (yonetici): verilen stok araclari + gelen araclar + fark plani tek istekte; geri alma butunuyle
  trades: () => apiFetch<TradeResponse[]>("/api/trades"),
  trade: (id: string) => apiFetch<TradeResponse>(`/api/trades/${id}`),
  addTrade: (request: TradeRequest) => apiFetch<TradeResponse>("/api/trades", json(request)),
  undoTrade: (id: string) => apiFetch<void>(`/api/trades/${id}`, { method: "DELETE" }),
  paymentPlans: (id: string) => apiFetch<PaymentPlanResponse[]>(`/api/vehicles/${id}/payment-plans`),
  installments: (f: { status?: InstallmentStatus; direction?: PlanDirection; from?: string; to?: string } = {}) => {
    const p = new URLSearchParams();
    Object.entries(f).forEach(([k, v]) => { if (v) p.set(k, v); });
    const qs = p.toString();
    return apiFetch<InstallmentResponse[]>(`/api/installments${qs ? `?${qs}` : ""}`);
  },
  collect: (id: string, accountId: string | null, date: string, amountCents: number | null = null, cashToMe: boolean | null = null) =>
    apiFetch<InstallmentResponse>(`/api/installments/${id}/collect`, json({ accountId, date, amountCents, cashToMe })),
  addOpenItems: (contactId: string, request: OpenItemsRequest) =>
    apiFetch<PaymentPlanResponse>(`/api/contacts/${contactId}/open-items`, json(request)),
  removeOpenItems: (planId: string) => apiFetch<void>(`/api/contacts/open-items/${planId}`, { method: "DELETE" }),
  removeOpenItemInstallment: (planId: string, installmentId: string) =>
    apiFetch<void>(`/api/contacts/open-items/${planId}/installments/${installmentId}`, { method: "DELETE" }),
  // Gecmis cari satiri tutari: alacak / borc toplami da degisir
  resizeOpenItemInstallment: (planId: string, installmentId: string, amountCents: number) =>
    apiFetch<InstallmentResponse>(`/api/contacts/open-items/${planId}/installments/${installmentId}/amount`,
      { method: "PATCH", body: JSON.stringify({ amountCents }) }),
  endorse: (id: string, toContactId: string, targetInstallmentId: string | null, date: string) =>
    apiFetch<InstallmentResponse>(`/api/installments/${id}/endorse`, json({ toContactId, targetInstallmentId, date })),
  bounce: (id: string) => apiFetch<InstallmentResponse>(`/api/installments/${id}/bounce`, { method: "POST" }),
  undoInstallment: (id: string) => apiFetch<InstallmentResponse>(`/api/installments/${id}/undo`, { method: "POST" }),
  updateInstallment: (id: string, dueDate: string, noteNo: string | null, bankName: string | null = null, drawerName: string | null = null, description: string | null = null) =>
    apiFetch<InstallmentResponse>(`/api/installments/${id}`, json({ dueDate, noteNo, bankName, drawerName, description }, "PATCH")),
  // Sermaye ve kasa islemleri (sadece ADMIN)
  partners: () => apiFetch<Partner[]>("/api/partners"),
  removePartner: (userId: string) => apiFetch<void>(`/api/partners/${userId}`, { method: "DELETE" }),
  setPartnerBase: (userId: string, base: CapitalBase) => apiFetch<Partner>(`/api/partners/${userId}/base`, json({ base }, "PUT")),
  holders: () => apiFetch<Holder[]>("/api/holders"),
  holdings: () => apiFetch<HoldingsResponse>("/api/holdings"),
  capitalTransfer: (request: CapitalTransferRequest) => apiFetch<LedgerEntryResponse>("/api/capital-transfers", json(request)),
  // Kisiler arasi borc (V33): acik borclar, borc ver, geri ode
  loans: () => apiFetch<LoanBalance[]>("/api/loans"),
  lend: (request: LoanRequest) => apiFetch<LedgerEntryResponse>("/api/loans", json(request)),
  repayLoan: (request: LoanRequest) => apiFetch<LedgerEntryResponse>("/api/loans/repayments", json(request)),
  moveCapital: (userId: string, request: CapitalMovementRequest) =>
    apiFetch<LedgerEntryResponse>(`/api/partners/${userId}/capital`, json(request)),
  periodProfit: (from: string, to: string) => apiFetch<PeriodProfit>(`/api/reports/period-profit?from=${from}&to=${to}`),
  // "Diger kazanclar" kartinin detayi: donemdeki hareketler tek tek
  otherIncomeEntries: (from: string, to: string) =>
    apiFetch<LedgerEntryResponse[]>(`/api/reports/period-profit/other-incomes?from=${from}&to=${to}`),
  allocateProfit: (request: ProfitAllocationRequest) => apiFetch<LedgerEntryResponse>("/api/profit-allocations", json(request)),
  transfer: (request: TransferRequest) => apiFetch<LedgerEntryResponse>("/api/transfers", json(request)),
  openingBalance: (request: OpeningBalanceRequest) => apiFetch<LedgerEntryResponse>("/api/opening-balances", json(request)),
  payUser: (userId: string, request: ContactPaymentRequest) =>
    apiFetch<LedgerEntryResponse>(`/api/users/${userId}/payments`, json(request)),
  payContact: (contactId: string, request: ContactPaymentRequest) =>
    apiFetch<LedgerEntryResponse>(`/api/contacts/${contactId}/payments`, json(request)),
  statement: (contactId: string) => apiFetch<ContactStatement>(`/api/contacts/${contactId}/statement`),
  contacts: (q = "") => apiFetch<ContactResponse[]>(`/api/contacts${q.trim() ? `?q=${encodeURIComponent(q.trim())}` : ""}`),
  addContact: (request: ContactRequest) => apiFetch<ContactResponse>("/api/contacts", json(request)),
  updateContact: (id: string, request: ContactRequest) => apiFetch<ContactResponse>(`/api/contacts/${id}`, json(request, "PUT")),
  staff: () => apiFetch<StaffSummary[]>("/api/staff"),
  catalogMakes: () => apiFetch<CatalogItem[]>("/api/catalog/makes"),
  catalogModels: (make: string) => apiFetch<CatalogItem[]>(`/api/catalog/makes/${encodeURIComponent(make)}/models`),
  monthlyTrades: (year: number, month: number) => apiFetch<MonthlyTrades>(`/api/reports/monthly-trades?year=${year}&month=${month}`),
  yearlyTrades: (year: number) => apiFetch<YearlyTrades>(`/api/reports/yearly-trades?year=${year}`),
  dashboard: () => apiFetch<DashboardResponse>("/api/dashboard"),
  // Para defteri (sadece ADMIN)
  accounts: () => apiFetch<AccountResponse[]>("/api/accounts"),
  addBank: (name: string) => apiFetch<AccountResponse>("/api/accounts", json({ name })),
  renameBank: (id: string, name: string) => apiFetch<AccountResponse>(`/api/accounts/${id}`, json({ name }, "PUT")),
  // Hic hareketi yoksa silinir; varsa bakiyesi 0 iken arsivlenir (gecmis hareketlerde adi kalir)
  removeBank: (id: string) => apiFetch<void>(`/api/accounts/${id}`, { method: "DELETE" }),
  ledgerEntries: (accountId: string | null) =>
    apiFetch<LedgerEntryResponse[]>(`/api/ledger-entries${accountId ? `?accountId=${accountId}` : ""}`),
  correctEntry: (id: string) => apiFetch<LedgerEntryResponse>(`/api/ledger-entries/${id}/correct`, { method: "POST" }),
  addExpense: (request: ExpenseRequest) => apiFetch<LedgerEntryResponse>("/api/expenses", json(request)),
  addIncome: (request: IncomeRequest) => apiFetch<LedgerEntryResponse>("/api/incomes", json(request)),
  expenses: (from: string | null, to: string | null) =>
    apiFetch<LedgerEntryResponse[]>(`/api/expenses?${new URLSearchParams({ ...(from ? { from } : {}), ...(to ? { to } : {}) })}`),
  // Duzenle: eski kayit terslenir + yeni kayit; sil: ters kayit (defter degismez)
  addExpenses: (items: ExpenseRequest[]) => apiFetch<LedgerEntryResponse[]>("/api/expenses/bulk", json({ items })),
  updateExpense: (id: string, request: ExpenseRequest) => apiFetch<LedgerEntryResponse>(`/api/expenses/${id}`, json(request, "PUT")),
  deleteExpense: (id: string) => apiFetch<LedgerEntryResponse>(`/api/expenses/${id}`, { method: "DELETE" }),
  categories: (root: ExpenseRoot) => apiFetch<CategoryResponse[]>(`/api/expense-categories?root=${root}`),
  // Konsinye araca cepten masraf (sadece takip; para hareketi yok)
  pocketExpenses: (vehicleId: string) => apiFetch<PocketExpenseResponse[]>(`/api/vehicles/${vehicleId}/pocket-expenses`),
  addPocketExpense: (request: ExpenseRequest) => apiFetch<PocketExpenseResponse>("/api/pocket-expenses", json(request)),
  deletePocketExpense: (id: string) => apiFetch<string>(`/api/pocket-expenses/${id}`, { method: "DELETE" }),
  vehicleCost: (vehicleId: string) => apiFetch<VehicleCost>(`/api/vehicles/${vehicleId}/cost`),
  // Kullanicilar (sadece ADMIN) ve herkesin kendi sifresi
  users: () => apiFetch<UserResponse[]>("/api/users"),
  addUser: (request: { fullName: string; phone: string | null; role: UserRole; password: string | null; canLogin: boolean; canTrade: boolean; canAddExpense: boolean }) =>
    apiFetch<UserResponse>("/api/users", json(request)),
  updateUser: (id: string, request: { fullName: string; role: UserRole; active: boolean; canLogin?: boolean; canTrade?: boolean; canAddExpense?: boolean; phone?: string | null }) =>
    apiFetch<UserResponse>(`/api/users/${id}`, json(request, "PATCH")),
  resetUserPassword: (id: string, password: string) => apiFetch<void>(`/api/users/${id}/reset-password`, json({ password })),
  changePassword: (currentPassword: string, newPassword: string) =>
    apiFetch<void>("/api/auth/change-password", json({ currentPassword, newPassword })),
  // Odeme gunu bildirimleri (sadece ADMIN); anahtar bossa sunucuda bildirim kapali
  pushPublicKey: () => apiFetch<{ publicKey: string }>("/api/push/public-key"),
  subscribePush: (endpoint: string, p256dh: string, auth: string) =>
    apiFetch<void>("/api/push/subscribe", json({ endpoint, keys: { p256dh, auth } })),
  unsubscribePush: (endpoint: string) => apiFetch<void>("/api/push/subscribe", json({ endpoint }, "DELETE")),
};

export function isAdminDetail(d: VehicleDetail | VehicleDetailAdmin): d is VehicleDetailAdmin {
  return "vehicle" in d;
}

export function vehicleIdOf(d: VehicleDetail | VehicleDetailAdmin): string {
  return isAdminDetail(d) ? d.vehicle.id : d.id;
}
