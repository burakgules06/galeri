// Backend'in her cevabi bu zarfla gelir (GenericResponse).
export interface ApiEnvelope<T> {
  success: boolean;
  code: number;
  message: string | null;
  data: T;
  requestId: string | null;
}

export type Role = "SUPER_ADMIN" | "ADMIN" | "INVESTOR" | "STAFF";

export interface LoginResponse {
  token: string;
  fullName: string;
  role: Role;
  /** Calisan pesin arac alim / satimi girebilir mi (yonetici "araç alıp satabilir" isaretlediyse) */
  canTrade?: boolean;
  canAddExpense?: boolean;
  tenantName: string;
}

// ---- Arac (backend: model/response) ----
export type Fuel = "GASOLINE" | "DIESEL" | "LPG" | "GASOLINE_LPG" | "HYBRID" | "ELECTRIC";
export type Transmission = "MANUAL" | "AUTOMATIC" | "SEMI_AUTOMATIC";
export type VehicleStatus = "IN_STOCK" | "SOLD" | "CLOSED";
export type PartCondition = "ORIGINAL" | "LOCALLY_PAINTED" | "PAINTED" | "REPLACED";
export type BodyPart =
  | "FRONT_BUMPER" | "HOOD" | "ROOF" | "TRUNK_LID" | "REAR_BUMPER"
  | "LEFT_FRONT_FENDER" | "LEFT_FRONT_DOOR" | "LEFT_REAR_DOOR" | "LEFT_REAR_FENDER"
  | "RIGHT_FRONT_FENDER" | "RIGHT_FRONT_DOOR" | "RIGHT_REAR_DOOR" | "RIGHT_REAR_FENDER";
export type ContactType = "PERSON" | "ORGANIZATION";
// Sahiplik: galeri (varsayilan), konsinye (sahibi bir kisi, galeri komisyon alir), ortak (Havuz ve/veya ortaklar).
export type Ownership = "DEALER" | "CONSIGNMENT" | "CO_OWNED";
export type CommissionType = "RATE" | "FIXED";   // RATE: baz puan (%3 = 300), FIXED: kurus
// Ortak aracta katkinin kaynagi: sermayeden (nakitteki sermaye araca baglanir), cepten (otomatik sermaye girisi), hibrit.
export type ContributionSource = "CAPITAL" | "POCKET" | "HYBRID";
/** Ortak aracin sahibi kullanici (dukkan sahibi ya da sermayedar). profitShareBp null = sahiplik payi. HYBRID'de pocketCents cepten kisim. */
export interface ShareRequest {
  userId: string; shareBp: number; profitShareBp: number | null; source: ContributionSource | null; pocketCents: number | null;
}
/** contributionCents: odenmis katki. Satilmis aracta profitCents kar payi (dukkan payi dusulmus), receivableCents = katki + kar payi. */
export interface ShareResponse {
  userId: string; name: string; owner: boolean;   // owner: dukkan sahibinin payi (parasi kasadan, kari donem karina)
  shareBp: number; profitShareBp: number; source: ContributionSource; pocketCents: number | null;
  contributionCents: number; profitCents: number | null; receivableCents: number | null;
  collectedCents: number | null;   // satilmis aracta tahsil edildikce bu sahibe dagitilan (alacak - bu = bekleyen)
  // Satilmis aracta karin dokumu: masraf oncesi kar payi, masraf payi (kardan duser), dukkan payi (ortakta eksi, dukkan
  // sahibinde arti), masraf iadesi (masrafi kasa odedi: dukkan sahibine doner)
  grossProfitCents: number | null; expenseShareCents: number | null; shopCutCents: number | null; expenseRefundCents: number | null;
}
// Ortak arac satisinda ortagin alacagi: sermayede kalsin / nakit ode (tamami) / hibrit (amountCents kadari nakit)
export type OwnerReturnMode = "KEEP" | "CASH" | "HYBRID";
export interface OwnerReturnRequest { userId: string; mode: OwnerReturnMode; amountCents: number | null; accountId: string | null }

export interface DamageSummary { locallyPainted: number; painted: number; replaced: number }

export interface VehicleSummary {
  id: string;
  plate: string;
  make: string;
  model: string;
  modelYear: number;
  mileageKm: number;
  fuel: Fuel;
  transmission: Transmission;
  color: string | null;
  status: VehicleStatus;
  purchaseDate: string;
  saleDate: string | null;
  daysInStock: number;
  damage: DamageSummary;
  buyer: ContactSummary | null;   // sadece ADMIN'de dolu
  ownership: Ownership;
}

export interface VehicleDetail {
  id: string;
  plate: string;
  make: string;
  model: string;
  modelYear: number;
  mileageKm: number;
  fuel: Fuel;
  transmission: Transmission;
  color: string | null;
  tramerCents: number | null;
  notes: string | null;
  status: VehicleStatus;
  purchaseDate: string;
  saleDate: string | null;
  daysInStock: number;
  parts: Record<BodyPart, PartCondition>;
  ownership: Ownership;
  equipment: string[];   // donanimlar (cam tavan, 360° kamera ...), girildigi sirayla
  importStatus: string | null;          // ithalat durumu, serbest metin
  inspectionValidUntil: string | null;  // muayene bitisi (ayin ilk gunu, YYYY-MM-01)
}

export interface ContactSummary { id: string; name: string; phone: string | null }
export interface StaffSummary { id: string; name: string | null }

/** Marka / model katalogu: custom = galeriye ozel ekleme ("Listede yok" ile eklendi) */
export interface CatalogItem { name: string; custom: boolean }

// Kullanicilar ekrani (sadece ADMIN). self: oturumdaki kullanicinin kendisi.
// ADMIN = dukkan sahibi, INVESTOR = sermayedar, STAFF = calisan. Giris kapali kullanicinin telefonu olmayabilir.
export type UserRole = "ADMIN" | "INVESTOR" | "STAFF";
export interface UserResponse {
  id: string; fullName: string | null; phone: string | null; role: UserRole; active: boolean; self: boolean;
  canLogin: boolean; canTrade: boolean; canAddExpense: boolean;
}

// Sadece ADMIN'e gelir. STAFF'a dogrudan VehicleDetail gelir.
export interface VehicleDetailAdmin {
  vehicle: VehicleDetail;
  seller: ContactSummary | null;
  boughtBy: StaffSummary | null;
  actualPurchaseCents: number | null;
  officialPurchaseCents: number | null;
  buyer: ContactSummary | null;
  soldBy: StaffSummary | null;
  salePriceCents: number | null;
  purchaseAccountId: string | null;
  consignor: ContactSummary | null;      // konsinye: aracin sahibi
  commissionType: CommissionType | null;
  commissionRateBp: number | null;
  commissionCents: number | null;
  shares: ShareResponse[];               // ortak arac: sahipler (Havuz dahil), paylari ve katkilari
  shopCutType: CommissionType | null;    // ortak arac: istege bagli dukkan payi
  shopCutRateBp: number | null;
  shopCutCents: number | null;
  sellerUser: ContactSummary | null;       // araci panel kullanicisindan aldik
  sellerCapitalCents: number | null;       // bedelin onun sermayesine eklenen kismi
  buyerUser: ContactSummary | null;        // araci panel kullanicisina sattik
  transferFromVehicleId: string | null;    // "satmak icin al" ile gelen kayit: eski kayit
  transferToVehicleId: string | null;      // satilan kayit: alanin stogundaki yeni kayit
  pocketCents: number;                     // dukkan sahibinin cebinden odedigi kisim (kasadan cikmadi, sermayesine eklendi)
  boughtInTradeId: string | null;          // takasla geldiyse takasi
  soldInTradeId: string | null;            // takasla satildiysa takasi
}

/** Takas: ayni kisiyle ayni gun stoktan arac verip arac almak. Gelen araclar arac formundaki bilgilerle; takas degeri actualPurchaseCents. */
export interface TradeRequest {
  tradeDate: string;
  contactId: string;
  handledById: string | null;
  outgoing: { vehicleId: string; valueCents: number }[];
  incoming: VehicleRequest[];
  difference: InstallmentRequest[];   // toplami |verilenler - gelenler|; fark yoksa bos
  description: string | null;
}

export interface TradeItem {
  vehicleId: string; plate: string; make: string; model: string; modelYear: number; status: VehicleStatus; valueCents: number;
}

/** differenceCents = verilenler - gelenler: arti ise kisi bize oder, eksi ise biz kisiye oderiz. */
export interface TradeResponse {
  id: string;
  tradeDate: string;
  contact: ContactSummary;
  handledBy: StaffSummary | null;
  description: string | null;
  outgoing: TradeItem[];
  incoming: TradeItem[];
  outgoingCents: number;
  incomingCents: number;
  differenceCents: number;
}

// Ana tur: musteri / alis yaptiklarim (arac aldigimiz kisi) / tedarikci. Bicim (type): bireysel / tuzel.
export type ContactKind = "CUSTOMER" | "SELLER" | "SUPPLIER";
export interface ContactResponse {
  id: string; name: string; phone: string | null; type: ContactType; notes: string | null;
  kind?: ContactKind; tags?: ("SOLD_TO" | "BOUGHT_FROM")[];   // tags: islemlerden otomatik
}

export interface MonthlyVehicle { vehicleId: string; plate: string; make: string; model: string; date: string }
export interface StaffMonthly { staffId: string | null; name: string; bought: MonthlyVehicle[]; sold: MonthlyVehicle[] }
export interface MonthlyTrades { year: number; month: number; staff: StaffMonthly[] }

export type TradeKind = "BOUGHT" | "SOLD";
export interface TradeItem {
  vehicleId: string; plate: string; make: string; model: string; modelYear: number; mileageKm: number;
  kind: TradeKind; date: string; staffId: string | null; staffName: string;
}
export interface YearlyTrades { year: number; staff: StaffSummary[]; items: TradeItem[] }

// ---- Ana ekran (sadece ADMIN). Tutarlar kurus, paylar baz puan (10000 = %100). ----
export interface PartnerShare { userId: string; name: string; owner: boolean; capitalCents: number; shareBasisPoints: number }
export interface ContactBalance { contactId: string | null; name: string; phone: string | null; amountCents: number }
export interface MonthStat { year: number; month: number; bought: number; sold: number; revenueCents: number; profitCents: number; commissionCents: number }
export interface DashboardResponse {
  cashCents: number;
  bankCents: number;
  capitalCents: number;
  receivableCents: number;
  payableCents: number;
  partners: PartnerShare[];
  receivables: ContactBalance[];
  payables: ContactBalance[];
  inStockCount: number;           // konsinye haric
  consignmentCount: number;       // stoktaki konsinye araclar; stok maliyetine girmez
  stockCostCents: number;
  averageDaysInStock: number;
  months: MonthStat[];
  overdueCount: number;            // geciken tahsilat adedi
  overdueCents: number;
  week: InstallmentResponse[];     // bugun + 6 gun, odenmemis (tahsilat ve odeme)
  weekCollectCents: number;
  weekPayCents: number;
}

export interface VehicleRequest {
  plate: string;
  make: string;
  model: string;
  modelYear: number;
  fuel: Fuel;
  transmission: Transmission;
  mileageKm: number;
  color: string | null;
  tramerCents: number | null;
  notes: string | null;
  purchaseDate: string;
  sellerId: string | null;
  importStatus?: string | null;
  inspectionValidUntil?: string | null;   // YYYY-MM-01
  boughtById: string | null;
  actualPurchaseCents: number | null;
  officialPurchaseCents: number | null;
  purchaseAccountId: string | null;                // pesin alis
  purchasePlan: InstallmentRequest[] | null;       // senetli / taksitli alis (odenmis taksitler haric)
  ownership: Ownership;
  consignorId: string | null;
  commissionType: CommissionType | null;
  commissionRateBp: number | null;
  commissionCents: number | null;
  shares: ShareRequest[] | null;
  addToCatalog: boolean | null;   // "Listede yok": once galerinin katalogune eklenir
  catalogModel: string | null;    // kataloga eklenecek temel model (paketsiz)
  shopCutType: CommissionType | null;   // ortak arac: dukkan payi (ortaklarin kar payindan havuza)
  shopCutRateBp: number | null;
  shopCutCents: number | null;
  sellerUserId?: string | null;          // araci panel kullanicisindan aldik (sellerId yerine)
  sellerCapitalCents?: number | null;    // bedelin kasadan cikmayip onun sermayesine eklenen kismi
  pocketCents?: number | null;           // dukkan sahibinin cebinden odedigi kisim: kasadan cikmaz, sermayesine eklenir
  shortfallLoans?: ShortfallLoan[] | null; // ortak / konsinye: nakdi yetmeyen kisiye dukkan sahibi borc verir (ayni kayitta)
}

export interface SaleRequest {
  saleDate: string;
  buyerId: string | null;
  soldById: string | null;
  salePriceCents: number;
  installments: InstallmentRequest[] | null;   // kisiye satista toplami salePriceCents'e kurusu kurusuna esit
  ownerReturns: OwnerReturnRequest[] | null;   // ortak arac: ortaga donus (bos = sermayede kalir)
  // Panel kullanicisina satis: taksit yok; buyerCapitalCents sermayesinden, kalani cashAccountId'ye nakit.
  // transfer = "satmak icin al": arac onun stoguna yeni kayitla girer.
  buyerUserId?: string | null;
  transfer?: boolean | null;
  buyerCapitalCents?: number | null;
  cashAccountId?: string | null;
}

// ---- Odeme plani ve taksitler (sadece ADMIN). Tutarlar kurus. ----
export type PlanDirection = "SALE" | "PURCHASE";
// TRADE: takasla kapanan kisim (sadece takas kaydinda olusur, aninda odenmis; tek basina geri alinmaz)
export type PaymentMethod = "CASH" | "TRANSFER" | "PROMISSORY_NOTE" | "INSTITUTION" | "CHEQUE" | "OPEN_ACCOUNT" | "CREDIT_CARD" | "TRADE";
export type InstallmentStatus = "PAID" | "OVERDUE" | "UPCOMING";
export interface VehicleRef { id: string; plate: string; make: string; model: string }

export interface InstallmentRequest {
  dueDate: string;
  amountCents: number;
  method: PaymentMethod;
  noteNo: string | null;
  payerId: string | null;   // bos: alici; INSTITUTION'da kurum zorunlu
  paidNow: boolean;         // pesinat: ayni islemde accountId'ye tahsil edilir
  accountId: string | null;
  bankName?: string | null;     // cek
  drawerName?: string | null;   // cek: keside eden
  description?: string | null; // istege bagli aciklama (her yontem)
  endorseInstallmentId?: string | null;   // sadece alis: portfoydeki bu cek / senet bu satirla ciro edilir
}

export interface InstallmentResponse {
  id: string;
  planId: string;
  direction: PlanDirection;
  vehicle: VehicleRef | null;
  seq: number;
  count: number;
  dueDate: string;
  amountCents: number;
  method: PaymentMethod;
  noteNo: string | null;
  payer: ContactSummary;
  counterparty: ContactSummary;
  status: InstallmentStatus;
  daysLate: number;
  paidEntryId: string | null;
  paidAt: string | null;
  bankName: string | null;
  drawerName: string | null;
  endorsedTo: ContactSummary | null;   // ciro edildiyse cekin / senedin verildigi kisi
  bounced: boolean;                     // karsiliksiz cikti, hala acik
  downPayment: boolean;                 // plan kurulurken alinan / odenen pesinat
  number: number;                       // pesinat haric taksit no (pesinatta 0)
  installmentCount: number;             // pesinat haric taksit sayisi
  holder: ContactSummary | null;        // gecmis senet / cek sermayedarinsa: tahsil edildikce onun sermayesine
  description: string | null;           // istege bagli aciklama (her yontem)
  planCreatedAt: string | null;         // planin kuruldugu an (siralama)
  planCreatedBy: string | null;         // plani (senedi / ceki) kaydeden kullanici
  userIds: string[];                    // parasi kimin: aracin sahipleri ya da evrak sahibi (kisi secimi)
}

// Toplu satis: ayni aliciya birden fazla arac, toplam uzerinden tek plan.
export interface BasketSaleRequest {
  saleDate: string;
  buyerId: string;
  soldById: string | null;
  items: { vehicleId: string; salePriceCents: number }[];
  installments: InstallmentRequest[];
}

// Gecmis senet / cek aktarimi (aracsiz plan). SALE: kisi bize borclu, PURCHASE: biz borcluyuz.
export interface OpenItemsRequest { direction: PlanDirection; date: string; installments: InstallmentRequest[]; holderId?: string | null }

export interface PaymentPlanResponse {
  id: string;
  direction: PlanDirection;
  vehicleId: string | null;   // bos: gecmis senet / cek (aracsiz)
  counterparty: ContactSummary;
  totalCents: number;
  paidCents: number;
  remainingCents: number;
  overdueCents: number;
  installments: InstallmentResponse[];
  basket: { vehicle: VehicleRef; salePriceCents: number }[];   // toplu satista sepetteki araclar (normal planda bos)
}

export interface StatementLine {
  entryId: string;
  date: string;
  type: LedgerEntryType;
  description: string | null;
  vehicle: VehicleRef | null;
  amountCents: number;    // arti: cariye giren (bize borclandi), eksi: cariden cikan
  runningCents: number;
  reversal: boolean;
}
export interface ContactStatement {
  contact: ContactResponse;
  balanceCents: number;   // arti: alacak, eksi: verecek
  lines: StatementLine[];
  openInstallments: InstallmentResponse[];
}
export interface ContactRequest { name: string; phone: string | null; type: ContactType; notes: string | null; kind?: ContactKind | null }

// ---- Para defteri (sadece ADMIN). Tutarlar kurus. ----
export type AccountType = "CASH" | "BANK" | "BALANCE" | "CAPITAL" | "VEHICLE" | "EXPENSE" | "INCOME" | "OPENING";
export type LedgerEntryType =
  | "VEHICLE_PURCHASE" | "VEHICLE_EXPENSE" | "GENERAL_EXPENSE" | "CAPITAL" | "VEHICLE_SALE" | "COLLECTION" | "PAYMENT"
  | "CONSIGNMENT_SETTLEMENT" | "PROFIT_ALLOCATION" | "TRANSFER" | "OPENING_BALANCE" | "VEHICLE_PROFIT_SHARE" | "CAPITAL_TRANSFER" | "PARTNER_SALE_SETTLEMENT" | "OTHER_INCOME"
  | "LOAN" | "LOAN_REPAYMENT";   // kisiler arasi borc (V33)
export type ExpenseRoot = "VEHICLE" | "GENERAL" | "INCOME";   // INCOME: diger kazanc kategorileri

export interface AccountSummary { id: string; type: AccountType; name: string; userId?: string | null }
export interface AccountResponse extends AccountSummary { balanceCents: number }

// Kasa / banka hesabindaki paranin kisilere dagilimi (dukkan sahibi kalan). parts toplami = balanceCents.
export interface HoldingsResponse { accounts: AccountHoldings[]; unassigned: AccountHoldings["parts"] }
export interface AccountHoldings {
  accountId: string; name: string; type: AccountType; balanceCents: number;
  parts: { userId: string | null; name: string; owner: boolean; cents: number }[];
}

export interface LedgerEntryResponse {
  id: string;
  date: string;
  type: LedgerEntryType;
  source: AccountSummary;
  target: AccountSummary;
  amountCents: number;
  vehicle: { id: string; plate: string; make: string; model: string } | null;
  category: string | null;
  description: string | null;
  correctedEntryId: string | null;   // doluysa bu bir duzeltme hareketi
  corrected: boolean;                // true ise bu hareket ters hareketle iptal edildi
  createdBy: string | null;
  userIds?: string[];   // hareketin ilgili oldugu kullanicilar (Kasa'da kisi filtresi)
  // Islem sonrasi kasa / banka bakiyesi (hareket yazildigi anin fotografi); kasa / banka degilse ya da gorme yetkisi yoksa null
  sourceBalanceAfterCents?: number | null;
  targetBalanceAfterCents?: number | null;
  createdAt: string;
}

export interface CategoryResponse { id: string; name: string; root: ExpenseRoot; parentId: string | null; usage: number }

// CONSIGNMENT: purchase = sahibinin alis bedeli (girildiyse), expenseCents = galerinin ustlendigi (eski) masraf, kar = komisyon - expenseCents.
export interface VehicleCost {
  vehicleId: string;
  ownership: Ownership;
  purchaseCents: number;
  purchaseInLedger: boolean;
  expenseCents: number;
  totalCents: number;
  salePriceCents: number | null;
  profitCents: number | null;
  commissionCents: number | null;
  ownerPayoutCents: number | null;   // konsinye: sahibinin alacagi (satis - komisyon)
  ownerChargedCents: number;         // konsinye: sahibine ait masraf (sermayesinden dusen; eski kayitta carisine yansitilan)
  ownerCollectedCents: number | null;   // konsinye: alacaginin tahsil edilip sermayesine gecen kismi
  shares: ShareResponse[];           // ortak arac: sahipler, katkilar, kar paylari
  entries: LedgerEntryResponse[];
  incomeCents: number;               // araca bagli diger kazanclar (noter / kredi komisyonu ...); satildiysa kara dahil
}

// Diger kazanc: secilen kasa / bankaya giris. vehicleId doluysa aracin karina, bossa donem karina.
export interface IncomeRequest {
  date: string; targetAccountId: string; amountCents: number; vehicleId: string | null;
  categoryId: null; categoryName: string | null; parentCategoryId: null; description: string | null;
}

export interface ExpenseRequest {
  date: string;
  sourceAccountId: string | null;   // paidByOwner ise bos
  amountCents: number;
  vehicleId: string | null;
  categoryId: string | null;
  categoryName: string | null;
  description: string | null;
  confirmNegative?: boolean | null; // konsinye aracta: sahibinin nakdi yetmiyorsa "eksiye dusecek, devam?" onayi (1061)
  paidByOwner?: boolean | null;    // dukkan gideri cepten (elden) odendi: kasa degismez, sermaye dusmez
}

// Konsinye araca cepten masraf: sadece takip, para hareketi yok
export interface PocketExpenseResponse {
  id: string;
  vehicleId: string;
  date: string;
  amountCents: number;
  categoryId: string | null;
  categoryName: string | null;
  description: string | null;
}

export interface ContactPaymentRequest { accountId: string; date: string; amountCents: number; description: string | null }

// ---- Sermaye, donem kari, kasa islemleri (sadece ADMIN). Tutarlar kurus, paylar baz puan. ----
// Sermaye CAPITAL hareketlerinden hesaplanir, hicbir yerde saklanmaz. Sermaye = nakitteki + araclarda bagli (ortak araclar).
export interface Partner {
  userId: string; name: string; phone: string | null; owner: boolean; capitalCents: number;
  cashCents: number; boundCents: number; shareBp: number;
}
export interface NetWorthOwner {
  userId: string | null; name: string; owner: boolean; shareBp: number; assetCents: number; debtCents: number;
  netCents: number; contributionCents: number;
}
export interface NetWorthResponse {
  cashCents: number; bankCents: number; stockCents: number; receivableCents: number; payableCents: number;
  totalCents: number; capitalCents: number; openingCents: number; undistributedCents: number; differenceCents: number;
  partners: Partner[];
  vehicles: { vehicle: VehicleRef; costCents: number; debtCents: number; owners: NetWorthOwner[] }[];
}
// Havuz modeli: sermayedarin sermayesi defterden, dukkan sahibininki havuzdan kalan. Yuzde sadece bilgi (tabana gore).
export type CapitalBase = "ALL" | "VEHICLES" | "CASH";
export interface Holder {
  userId: string | null; name: string; owner: boolean; base: CapitalBase; capitalCents: number; cashCents: number;
  vehicleCents: number; otherCents: number; shareBp: number; vehicles: { vehicle: VehicleRef; cents: number }[];
  balanceCents: number;   // kullanicinin carisi: artisi dukkana borclu, eksisi dukkan ona borclu
}
export interface CapitalTransferRequest {
  fromUserId: string; toUserId: string; date: string; amountCents: number; description: string | null;
  ownerLoan?: OwnerLoan | null;   // gonderenin nakdi yetmezse eksik kadar dukkan sahibi borc verir (ayni islemde)
}
export type CapitalDirection = "IN" | "OUT";
// Kisiler arasi borc (V33). accountId: paranin durdugu kasa / banka (borcta verenin, odemede borclunun o hesaptaki parasi)
export interface LoanRequest { lenderUserId: string; borrowerUserId: string; accountId: string; date: string; amountCents: number; description: string | null }
// borrower, lender'a outstandingCents borclu
export interface LoanBalance { lenderUserId: string; lenderName: string; borrowerUserId: string; borrowerName: string; outstandingCents: number }
export interface CapitalMovementRequest {
  direction: CapitalDirection; accountId: string; date: string; amountCents: number; description: string | null;
  ownerLoan?: OwnerLoan | null;   // cekiste nakdi yetmezse eksik kadar dukkan sahibi borc verir (ayni islemde)
}
/** Dukkan sahibinin borcu: accountId'de durur; pocket: cebinden koydu (once o hesaba sermaye girisi). */
export interface OwnerLoan { accountId: string; pocket: boolean }
/** Arac alisinda nakdi yetmeyen kisiye dukkan sahibinin borcu (sunucu eksik tutari kendisi hesaplar). */
export interface ShortfallLoan extends OwnerLoan { userId: string }
/** Parasi yetmeyen kisi ve eksik tutar (1036 / 1042 hata cevabinin data alani). */
export interface Shortfall { userId: string; name: string; shortfallCents: number }
export interface ProfitAllocationRequest { userId: string; date: string; amountCents: number; periodFrom: string; periodTo: string }
// holderUserId: kimin parasi tasiniyor (bos = dukkan sahibi); sermayedar gonderirse her zaman kendisi
export interface TransferRequest { fromAccountId: string; toAccountId: string; date: string; amountCents: number; description: string | null; holderUserId?: string | null }
export type OpeningSide = "RECEIVABLE" | "PAYABLE";
export interface OpeningBalanceRequest { accountId: string | null; contactId: string | null; side: OpeningSide | null; date: string; amountCents: number }

/**
 * CONSIGNMENT'ta profitCents komisyondur (costCents null). poolProfitCents havuza kalan: ortak aracta havuz payi + dukkan payi
 * (ortaklarin payi satista sermayelerine gecti).
 */
export interface SoldVehicleProfit {
  vehicle: VehicleRef; ownership: Ownership; saleDate: string; salePriceCents: number; costCents: number | null; profitCents: number;
  poolProfitCents: number;
}
export interface PartnerProfit {
  userId: string; name: string; owner: boolean;
  capitalCents: number;     // agirlik: donem sonu nakitteki sermaye (araclarda bagli kisim haric)
  shareBp: number;
  suggestedCents: number;   // net kar x pay (sadece bilgi)
  allocatedCents: number;   // donem icinde sermayeye eklenen
}
/** Havuzun kari: galeri araclari + ortak araclarda havuz payi + komisyon - genel giderler. coOwned: ortaklara yazilan paylar (nete girmez). */
export interface PeriodProfit {
  from: string; to: string; vehicles: SoldVehicleProfit[];
  vehicleProfitCents: number; commissionCents: number; generalExpenseCents: number; netCents: number;
  coOwnedProfitCents: number; partners: PartnerProfit[];
  otherIncomeCents: number;   // araca bagli olmayan diger kazanclar (araca bagli olanlar arac karinda)
  otherIncomes: { category: string | null; amountCents: number }[];
  people: PersonProfit[];     // kisi kisi: once dukkan sahibi (galerinin net kari), sonra ortaklar (ortak araclardaki paylari)
}

/** Donemin kari kisi kisi. Dukkan sahibinde profitCents galerinin net kari, araclarda havuz payi; ortakta ortak araclardaki paylari. */
export interface PersonProfit {
  userId: string; name: string; owner: boolean; profitCents: number;
  vehicles: { vehicle: VehicleRef; saleDate: string; profitCents: number }[];
}

// Musteri vitrini. url / thumbUrl API kokune gore goreli (apiUrl ile tam adres olur).
export interface ShowroomPhoto { id: string; url: string; thumbUrl: string; width: number; height: number }
export interface ShowroomListing {
  showInShowroom: boolean; listingPriceCents: number | null; listingDescription: string | null; photos: ShowroomPhoto[]; inStock: boolean;
}
export interface ShowroomSettings {
  slug: string; phone: string | null; address: string | null;
  dealerLicenseNo: string | null;   // yetki belge no; sahibinden aciklamasinda bilgi karti
  footerBannerUrl: string | null;   // alt banner (herkese acik adres, apiUrl ile); yoksa null
  contactCardUrl: string | null;    // iletisim karti gorseli (logonun altinda, logoyla ayni en ve boy); yoksa null
  logoUrl: string | null;   // galeri logosu (herkese acik adres, apiUrl ile); yoksa null
}
export interface PublicShowroomCard {
  id: string; make: string; model: string; modelYear: number; mileageKm: number; fuel: Fuel; transmission: Transmission;
  color: string | null; priceCents: number | null; cover: ShowroomPhoto | null; photoCount: number; paintedParts: number; replacedParts: number;
}
export interface PublicGallery { name: string; phone: string | null; vehicles: PublicShowroomCard[] }
export interface PublicVehicle {
  id: string; plate: string; make: string; model: string; modelYear: number; mileageKm: number; fuel: Fuel; transmission: Transmission;
  color: string | null; priceCents: number | null; tramerCents: number | null; description: string | null;
  parts: { part: BodyPart; condition: PartCondition }[]; photos: ShowroomPhoto[]; galleryName: string; phone: string | null;
  equipment: string[];
}
