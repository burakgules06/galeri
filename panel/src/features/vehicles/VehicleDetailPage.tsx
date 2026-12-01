import { useState, type ReactNode } from "react";
import { api, isAdminDetail } from "../../api/galeri";
import { formatDate, formatNumber, FUEL, monthYear, percent, STATUS, tl, TRANSMISSION } from "../../shared/format";
import type { BodyPart, ContactSummary, PocketExpenseResponse, ShareResponse, PartCondition, VehicleDetail, VehicleDetailAdmin, VehicleStatus } from "../../shared/types";
import { errorMessage, useLoad } from "../../shared/useLoad";
import { Plate } from "../../shared/ui/Plate";
import { Button, ErrorBox } from "../../shared/ui/Common";
import { DamageMap } from "./DamageMap";
import { DaysInStock } from "./DaysInStock";
import { EquipmentCard } from "./EquipmentCard";
import { OwnershipBadge } from "./OwnershipBadge";
import { PaymentPlanCard } from "./PaymentPlanCard";
import { SaleForm } from "./SaleForm";
import { ShowroomCard } from "./ShowroomCard";
import { IncomeForm } from "../ledger/IncomeForm";
import { StaffSaleForm } from "./StaffSaleForm";
import { TradeCard } from "./TradeCard";
import { TradeForm } from "./TradeForm";
import { VehicleForm } from "./VehicleForm";
import { BulkExpenseForm } from "../ledger/BulkExpenseForm";
import { ExpenseForm } from "../ledger/ExpenseForm";
import { useAuth } from "../../auth/useAuth";
import { LedgerEntryList } from "../ledger/LedgerEntryList";

// Durum renkleri: stokta (onayli, mavi), satildi (olumlu, yesil), kapandi (gri)
const STATUS_PILL: Record<VehicleStatus, string> = {
  IN_STOCK: "bg-plaka-acik text-plaka-koyu",
  SOLD: "bg-basari-zemin text-basari",
  CLOSED: "bg-yuzey-2 text-murekkep-2 border border-cizgi",
};

export function VehicleDetailPage({ id }: { id: string }) {
  const { data, setData, error, reload } = useLoad(() => api.vehicle(id), [id]);
  const [form, setForm] = useState<"edit" | "sell" | "trade" | null>(null);
  const [staffExpense, setStaffExpense] = useState(false);   // yetkili calisan: araca masraf (tutari sonra gormez)
  const [staffExpenseSaved, setStaffExpenseSaved] = useState(false);
  const { isAdmin, isInvestor, canTrade, canAddExpense } = useAuth();   // sermayedar kendi aracini fiyatlariyla gorur; sadece satar ve masraf ekler
  const [removeError, setRemoveError] = useState<string | null>(null);

  if (error) return <ErrorBox message={error} />;
  if (!data) return <p className="text-murekkep-2 py-10 text-center">Yükleniyor…</p>;

  const admin = isAdminDetail(data) ? data : null;
  const v: VehicleDetail = admin ? admin.vehicle : (data as VehicleDetail);

  // Yanlis giris: alis, odemeler, masraflar ve ortak katkilari terslenir, para geldigi yere doner
  const remove = async () => {
    if (!window.confirm(`${v.plate} kaldırılsın mı? Alış, masraflar ve ödemeler geri alınır, para geldiği hesaba döner.`)) return;
    setRemoveError(null);
    try {
      await api.removeVehicle(v.id);
      window.location.hash = "#/vehicles";
    } catch (e) {
      setRemoveError(errorMessage(e));
    }
  };

  return (
    <div>
      <a href="#/vehicles" className="inline-flex items-center gap-1 text-murekkep-2 font-semibold text-[15px] mb-3 hover:text-murekkep">
        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round"><path d="M15 6l-6 6 6 6" /></svg>
        Araçlar
      </a>

      <header className="flex flex-col md:flex-row md:items-end md:justify-between gap-4 mb-5">
        <div>
          <Plate plate={v.plate} size="lg" />
          <h1 className="font-cond text-[32px] md:text-[36px] leading-tight tracking-tight mt-3">
            <span className="font-bold">{v.make}</span> <span className="font-medium text-murekkep-2">{v.model}</span>
          </h1>
          <div className="flex flex-wrap items-center gap-2.5 mt-1.5">
            <span className="sayi font-semibold text-[18px]">{v.modelYear}</span>
            <span className={`text-[12.5px] font-semibold rounded-full px-2.5 py-1 ${STATUS_PILL[v.status]}`}>{STATUS[v.status]}</span>
            <OwnershipBadge ownership={v.ownership} className="py-1 px-2 text-[12.5px]" />
            <DaysInStock days={v.daysInStock} status={v.status} />
          </div>
        </div>
        {!admin && (canTrade || canAddExpense) && (
          <div className="flex gap-2">
            {canAddExpense && <Button variant="secondary" onClick={() => setStaffExpense(true)}>Masraf ekle</Button>}
            {canTrade && v.status === "IN_STOCK" && <Button onClick={() => setForm("sell")}>Satıldı olarak işaretle</Button>}
          </div>
        )}
        {admin && (
          <div className="flex gap-2">
            {!isInvestor && <Button variant="secondary" onClick={() => setForm("edit")}>Düzenle</Button>}
            {!isInvestor && v.status === "IN_STOCK" && !admin.boughtInTradeId && <Button variant="quiet" className="text-tehlike" onClick={remove}>Kaldır</Button>}
            {!isInvestor && v.status === "IN_STOCK" && <Button variant="secondary" onClick={() => setForm("trade")}>Takas</Button>}
            {v.status === "IN_STOCK" && <Button onClick={() => setForm("sell")}>Satıldı olarak işaretle</Button>}
          </div>
        )}
      </header>
      <ErrorBox message={removeError} />
      {staffExpenseSaved && <p role="status" className="mt-2 rounded-lg bg-yuzey-2 border border-cizgi px-3 py-2 text-[14px] text-basari font-semibold">Masraf kaydedildi.</p>}

      <div className="grid gap-4 lg:grid-cols-[1fr_380px]">
        <div className="space-y-4">
          <Card title="Teknik bilgiler">
            <dl className="grid grid-cols-2 sm:grid-cols-3 gap-x-4 gap-y-3">
              <Info label="Kilometre" value={`${formatNumber(v.mileageKm)} km`} numeric />
              <Info label="Yakıt" value={FUEL[v.fuel]} />
              <Info label="Vites" value={TRANSMISSION[v.transmission]} />
              <Info label="Renk" value={v.color ?? "—"} />
              <Info label="Tramer" value={v.tramerCents ? tl(v.tramerCents) : "Yok"} numeric />
              {v.importStatus && <Info label="İthalat" value={v.importStatus} />}
              {v.inspectionValidUntil && <Info label="Muayene bitişi" value={monthYear(v.inspectionValidUntil)} numeric />}
              <Info label="Alış tarihi" value={formatDate(v.purchaseDate)} />
              {v.saleDate && <Info label="Satış tarihi" value={formatDate(v.saleDate)} />}
            </dl>
            {v.notes && <p className="mt-4 pt-3 border-t border-cizgi text-[15px] whitespace-pre-line">{v.notes}</p>}
          </Card>

          {admin && (
            <Card title="Alış ve satış">
              <dl className="grid grid-cols-2 gap-x-4 gap-y-3">
                {v.ownership === "CONSIGNMENT" ? <>
                  <ContactInfo label="Aracın sahibi (konsinye)" contact={admin.consignor} link={false} />
                  <Info label="Alan çalışan" value={admin.boughtBy?.name ?? "—"} />
                  <Info label="Komisyon" numeric strong value={admin.commissionType === "RATE"
                    ? percent(admin.commissionRateBp ?? 0, 2) : tl(admin.commissionCents)} />
                </> : <>
                  <Info label="Kimden alındı" value={admin.transferFromVehicleId ? "Devir (satmak için al)"
                    : admin.sellerUser ? `${admin.sellerUser.name} (kullanıcı)` : admin.seller?.name ?? "—"} />
                  <Info label="Alan çalışan" value={admin.boughtBy?.name ?? "—"} />
                  <Info label="Gerçek alış bedeli" value={tl(admin.actualPurchaseCents)} numeric strong />
                  <Info label="Resmi alış bedeli" value={tl(admin.officialPurchaseCents)} numeric />
                  {admin.pocketCents > 0 && (
                    <Info label="Cepten ödenen (sermayeye eklendi)" value={tl(admin.pocketCents)} numeric />
                  )}
                  {admin.sellerUser && (admin.sellerCapitalCents ?? 0) > 0 && (
                    <Info label={`${admin.sellerUser.name} sermayesine`} value={tl(admin.sellerCapitalCents)} numeric />
                  )}
                </>}
                {v.ownership === "CO_OWNED" && (
                  <div className="col-span-2">
                    <dt className="etiket">Ortaklar</dt>
                    <dd className="mt-1 flex flex-wrap gap-x-4 gap-y-1 text-[15px]">
                      {admin.shares.map((s) => (
                        <span key={s.userId} className="font-semibold">
                          {s.name} <span className="sayi text-[16px] text-ortakli">{percent(s.shareBp)}</span>
                        </span>
                      ))}
                    </dd>
                  </div>
                )}
                {v.status !== "IN_STOCK" && <>
                  <Info label="Alıcı" value={admin.buyerUser ? `${admin.buyerUser.name} (kullanıcı)` : admin.buyer?.name ?? "—"} />
                  <Info label="Satan çalışan" value={admin.soldBy?.name ?? "—"} />
                  <Info label="Satış bedeli" value={tl(admin.salePriceCents)} numeric strong />
                </>}
                {(admin.transferFromVehicleId || admin.transferToVehicleId) && (
                  <div className="col-span-2 text-[14px]">
                    <a className="font-semibold text-plaka hover:underline"
                      href={`#/vehicles/${admin.transferFromVehicleId ?? admin.transferToVehicleId}`}>
                      {admin.transferFromVehicleId ? "Devredilen eski kaydı aç" : `${admin.buyerUser?.name ?? "Alan"} stoğundaki kaydı aç`}
                    </a>
                  </div>
                )}
              </dl>
            </Card>
          )}

          {admin && (
            <CostCard key={`${admin.actualPurchaseCents}-${admin.salePriceCents}-${admin.purchaseAccountId}-${v.ownership}-${admin.commissionRateBp}-${admin.commissionCents}`}
              vehicle={v} ownerName={admin.consignor?.name} />
          )}

          {/* Takas: aracin geldigi ve / veya verildigi takas; geri alma buradan */}
          {admin && !isInvestor && [admin.soldInTradeId, admin.boughtInTradeId].filter((t): t is string => !!t).map((t) => (
            <TradeCard key={t} tradeId={t} vehicleId={v.id}
              onUndone={(removed) => { if (removed) window.location.hash = "#/vehicles"; else reload(); }} />
          ))}

          {admin && v.ownership !== "CONSIGNMENT" && (
            <PaymentPlanCard key={`purchase-${admin.actualPurchaseCents}-${admin.seller?.id}-${v.purchaseDate}`} vehicleId={v.id}
              direction="PURCHASE" onChanged={reload} />
          )}

          {admin && v.status !== "IN_STOCK" && (
            <PaymentPlanCard key={`${v.status}-${admin.salePriceCents}`} vehicleId={v.id} onChanged={reload}
              onUndone={(d) => setData(d)} tradeLocked={!!admin.soldInTradeId} />
          )}
        </div>

        <div className="space-y-4 min-w-0">
          <Card title="Hasar durumu">
            <DamageEditor
              key={JSON.stringify(v.parts)}
              vehicleId={v.id}
              parts={v.parts}
              editable={!!admin && !isInvestor}
              onSaved={setData}
            />
          </Card>
          <EquipmentCard vehicleId={v.id} equipment={v.equipment ?? []} editable={!isInvestor && (isAdmin || canTrade)}
            onSaved={(equipment) => setData(admin ? { ...admin, vehicle: { ...v, equipment } } : { ...v, equipment })} />
          {admin && !isInvestor && <ShowroomCard vehicle={v} />}
        </div>
      </div>

      {admin && !isInvestor && <VehicleForm open={form === "edit"} onClose={() => setForm(null)} existing={admin}
        onSaved={(d) => { setData(d); setForm(null); }} />}
      {admin && <SaleForm open={form === "sell"} onClose={() => setForm(null)} vehicle={admin}
        onSaved={(d) => { setData(d); setForm(null); }} />}
      {admin && !isInvestor && <TradeForm open={form === "trade"} onClose={() => setForm(null)}
        initialVehicle={{ id: v.id, plate: v.plate, make: v.make, model: v.model, purchaseDate: v.purchaseDate }}
        onSaved={() => { setForm(null); reload(); }} />}
      {!admin && canAddExpense && <ExpenseForm open={staffExpense} vehicle={v} onClose={() => setStaffExpense(false)}
        onSaved={() => { setStaffExpense(false); setStaffExpenseSaved(true); }} />}
      {!admin && canTrade && <StaffSaleForm open={form === "sell"} onClose={() => setForm(null)} vehicle={v}
        onSaved={(d) => { setData(d); setForm(null); }} />}
    </div>
  );
}

// Maliyet = gercek alis + araca bagli masraflar (defterden). Kar sadece satilmis aracta.
// Konsinye: istege bagli sahibinin alisi; masraflar sahibinin sermayesinden (eski kayitta galeri ustlenir / carisine yansitilir);
// kar = komisyon (kardan) - galerinin ustlendigi eski masraflar. Cepten masraflar sadece listelenir, paraya etkisi yok.
// Ortakli: kar, ortaklarin payina gore bolunur (sadece gosterim).
function CostCard({ vehicle, ownerName }: { vehicle: VehicleDetail; ownerName?: string }) {
  const { data, error, reload } = useLoad(() => api.vehicleCost(vehicle.id), [vehicle.id]);
  const [expenseOpen, setExpenseOpen] = useState(false);
  const { isInvestor } = useAuth();
  const expenses = (data?.entries ?? []).filter((e) => e.type === "VEHICLE_EXPENSE");
  const incomes = (data?.entries ?? []).filter((e) => e.type === "OTHER_INCOME");
  const [incomeOpen, setIncomeOpen] = useState(false);
  const consignment = data?.ownership === "CONSIGNMENT";
  const pockets = useLoad(() => (consignment ? api.pocketExpenses(vehicle.id) : Promise.resolve([])), [vehicle.id, consignment]);
  const pocketTotal = (pockets.data ?? []).reduce((t, p) => t + p.amountCents, 0);
  const reloadAll = () => { reload(); pockets.reload(); };

  return (
    <Card title={consignment ? "Komisyon ve masraflar" : "Maliyet"}>
      <ErrorBox message={error} />
      {data && consignment && (
        <>
          <dl className="grid grid-cols-2 sm:grid-cols-3 gap-x-4 gap-y-3">
            <Info label="Komisyon" value={data.commissionCents == null ? "Satışta belli olur" : tl(data.commissionCents)}
              numeric={data.commissionCents != null} strong />
            {data.purchaseCents > 0 && <Info label="Sahibinin alışı" value={tl(data.purchaseCents)} numeric />}
            <Info label="Sahibinin masrafı" value={tl(data.ownerChargedCents)} numeric />
            {pocketTotal > 0 && <Info label="Cepten masraf" value={tl(pocketTotal)} numeric />}
            {data.expenseCents !== 0 && <Info label="Galerinin masrafı" value={tl(data.expenseCents)} numeric />}
            {data.profitCents != null && <>
              <Info label="Satış bedeli" value={tl(data.salePriceCents)} numeric />
              <ProfitInfo cents={data.profitCents} label="Galerinin kârı" />
            </>}
          </dl>
          {data.ownerPayoutCents != null && (
            <CollectedBar title={`${ownerName ?? "Sahibi"} · satıştan alacağı`}
              total={data.ownerPayoutCents} collected={data.ownerCollectedCents ?? 0}
              note="Borç yazılmaz: tahsil edildikçe sahibinin sermayesine geçer. Komisyon galerinin kârıdır." />
          )}
        </>
      )}
      {data && !consignment && (
        <>
          <dl className="grid grid-cols-2 sm:grid-cols-3 gap-x-4 gap-y-3">
            <div>
              <dt className="text-[13px] text-murekkep-2">Alış</dt>
              <dd className="font-cond text-[19px] font-medium">{tl(data.purchaseCents)}</dd>
              {!data.purchaseInLedger && data.purchaseCents > 0 && <dd className="text-[13px] text-uyari">Ödemesi kasaya işlenmedi</dd>}
            </div>
            <Info label="Masraflar" value={tl(data.expenseCents)} numeric />
            <Info label="Toplam maliyet" value={tl(data.totalCents)} numeric strong />
            {data.incomeCents !== 0 && <Info label="Kazançlar" value={tl(data.incomeCents)} numeric />}
            {data.profitCents != null && <>
              <Info label="Satış bedeli" value={tl(data.salePriceCents)} numeric />
              <ProfitInfo cents={data.profitCents} />
            </>}
          </dl>
          {data.shares.length > 0 && <SharesTable shares={data.shares} sold={data.profitCents != null} />}
        </>
      )}
      {data && (
        <>
          <div className="mt-4 pt-3 border-t border-cizgi">
            <div className="flex items-center justify-between mb-2">
              <h3 className="font-semibold text-[15px] text-murekkep-2">Masraf dökümü</h3>
              <Button variant="secondary" className="h-9" onClick={() => setExpenseOpen(true)}>Masraf ekle</Button>
            </div>
            {expenses.length === 0 && (pockets.data ?? []).length === 0
              ? <p className="text-[14px] text-murekkep-3">Bu araca henüz masraf girilmedi.</p>
              : expenses.length > 0 && <LedgerEntryList entries={expenses} direction={() => 0} onChange={reload} showVehicle={false} />}
            {(pockets.data ?? []).length > 0 && (
              <PocketExpenseList items={pockets.data ?? []} onChange={pockets.reload} />
            )}
          </div>
          {(incomes.length > 0 || !isInvestor) && (
            <div className="mt-4 pt-3 border-t border-cizgi">
              <div className="flex items-center justify-between mb-2">
                <h3 className="font-semibold text-[15px] text-murekkep-2">Kazançlar <span className="font-normal text-[13px] text-murekkep-3">noter, kredi komisyonu…</span></h3>
                {!isInvestor && <Button variant="secondary" className="h-9" onClick={() => setIncomeOpen(true)}>Kazanç ekle</Button>}
              </div>
              {incomes.length === 0
                ? <p className="text-[14px] text-murekkep-3">Bu araca bağlı kazanç yok. Girilen kazanç aracın kârına eklenir.</p>
                : <LedgerEntryList entries={incomes} direction={() => 1} onChange={reload} showVehicle={false} readOnly={isInvestor} />}
            </div>
          )}
        </>
      )}
      {expenseOpen && !isInvestor && <BulkExpenseForm vehicle={vehicle} onClose={() => setExpenseOpen(false)}
        onSaved={() => { setExpenseOpen(false); reloadAll(); }} />}
      <ExpenseForm open={expenseOpen && isInvestor} vehicle={vehicle} onClose={() => setExpenseOpen(false)}
        onSaved={() => { setExpenseOpen(false); reloadAll(); }} />
      {!isInvestor && <IncomeForm open={incomeOpen} vehicle={vehicle} onClose={() => setIncomeOpen(false)}
        onSaved={() => { setIncomeOpen(false); reloadAll(); }} />}
    </Card>
  );
}

// Ortakli aracin sahipleri: sahiplik (koydugu para) ve kar payi orani her zaman; satildiysa her tahsilatin kar payi
// oraniyla bolundugu, sahibin alacagi, su ana kadar ona dagitilan ve bekleyen.
// Masraf ya da dukkan payi varsa karin nasil olustugu satirin altinda gorunur
function hasBreakdown(s: ShareResponse): boolean {
  return s.grossProfitCents != null && ((s.expenseShareCents ?? 0) !== 0 || (s.shopCutCents ?? 0) !== 0 || (s.expenseRefundCents ?? 0) !== 0);
}

// Ornek (ortak): Masraf öncesi kâr 55.000 · Masraf payı −5.000 · Net kâr 50.000 · Satıştan alacağı 545.000
// Ornek (dukkan sahibi): Masraf öncesi kâr 55.000 · Masraf payı −5.000 · Net kâr 50.000 · Kasadan ödenen masraf geri +10.000 · Satıştan payı 555.000
function ProfitBreakdown({ s }: { s: ShareResponse }) {
  const cut = s.shopCutCents ?? 0;
  const refund = s.expenseRefundCents ?? 0;
  const total = (s.receivableCents ?? 0) + refund;
  const signed = (cents: number) => `${cents < 0 ? "−" : "+"}${tl(Math.abs(cents))}`;
  const item = (label: string, value: string, tone = "") => (
    <span className="inline-flex items-baseline gap-1 whitespace-nowrap">
      <span className="text-murekkep-2">{label}</span><span className={`sayi font-semibold ${tone}`}>{value}</span>
    </span>
  );
  return (
    <div className="rounded-lg bg-yuzey-2 px-3 py-2 text-[13px] flex flex-wrap gap-x-4 gap-y-1">
      {item("Masraf öncesi kâr", tl(s.grossProfitCents ?? 0))}
      {(s.expenseShareCents ?? 0) !== 0 && item("Masraf payı", signed(-(s.expenseShareCents ?? 0)), "text-tehlike")}
      {cut !== 0 && item(cut < 0 ? "Dükkân payı" : "Dükkân payı (ortaklardan)", signed(cut), cut < 0 ? "text-tehlike" : "text-basari")}
      {item("Net kâr", tl(s.profitCents ?? 0), (s.profitCents ?? 0) >= 0 ? "text-basari" : "text-tehlike")}
      {refund !== 0 && item("Kasadan ödenen masraf geri", signed(refund), "text-basari")}
      {item(s.owner ? "Satıştan payı" : "Satıştan alacağı", tl(total), "text-murekkep")}
    </div>
  );
}

function SharesTable({ shares, sold }: { shares: ShareResponse[]; sold: boolean }) {
  return (
    <div className="mt-4 pt-3 border-t border-cizgi">
      <h3 className="etiket mb-1">{sold ? "Satış parasının dağıtımı" : "Ortak payları"}</h3>
      {sold && <p className="text-[13px] text-murekkep-2 mb-3">Masraf öncesi kâr (satış − alış) kâr payı oranlarıyla bölünür, araç masrafı sahiplik oranıyla her ortağın kârından düşer. Masrafı kasa ödediği için dükkân sahibine geri döner. Ortağın alacağı koyduğu para + net kârı; her tahsilattan alacağı oranında payı sermayesine geçer.</p>}
      <div className="overflow-x-auto -mx-1 px-1">
        <table className="w-full text-[14px] min-w-[420px]">
          <thead>
            <tr className="text-left text-murekkep-2 text-[12px]">
              <th className="font-semibold py-1.5 pr-2">Sahip</th>
              <th className="font-semibold py-1.5 px-2 text-right">Sahiplik</th>
              <th className="font-semibold py-1.5 px-2 text-right">Kâr payı</th>
              <th className="font-semibold py-1.5 px-2 text-right">Koyduğu</th>
              {sold && <th className="font-semibold py-1.5 px-2 text-right">Kâr</th>}
              {sold && <th className="font-semibold py-1.5 pl-2 text-right">Tahsil / alacak</th>}
            </tr>
          </thead>
          <tbody className="divide-y divide-cizgi">
            {shares.map((s) => (
              <tr key={s.userId}>
                <td className="py-2 pr-2 font-semibold">
                  <span className="block truncate max-w-[160px]">{s.name}</span>
                  {s.owner && <span className="text-[11px] font-semibold text-plaka-koyu">Dükkân sahibi</span>}
                </td>
                <td className="py-2 px-2 text-right sayi">{percent(s.shareBp)}</td>
                <td className="py-2 px-2 text-right sayi font-bold text-ortakli">{percent(s.profitShareBp)}</td>
                <td className="py-2 px-2 text-right sayi whitespace-nowrap">{tl(s.contributionCents)}</td>
                {sold && (
                  <td className={`py-2 px-2 text-right sayi font-semibold whitespace-nowrap ${(s.profitCents ?? 0) >= 0 ? "text-basari" : "text-tehlike"}`}>
                    {(s.profitCents ?? 0) < 0 ? "−" : ""}{tl(Math.abs(s.profitCents ?? 0))}
                  </td>
                )}
                {sold && (
                  <td className="py-2 pl-2 text-right sayi whitespace-nowrap">
                    {s.owner || s.collectedCents == null ? <span className="text-murekkep-3">kasada</span>
                      : <>{tl(s.collectedCents)}<span className="text-murekkep-3"> / {tl(s.receivableCents)}</span></>}
                  </td>
                )}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      {sold && shares.some(hasBreakdown) && (
        <ul className="mt-3 space-y-2">
          {shares.filter(hasBreakdown).map((s) => (
            <li key={s.userId}>
              <p className="text-[13px] font-semibold mb-1">{s.name} · kâr dökümü</p>
              <ProfitBreakdown s={s} />
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

// Satistan alacagin ne kadari tahsil edilip sahibine gecti
function CollectedBar({ title, total, collected, note }: { title: string; total: number; collected: number; note: string }) {
  const pct = total > 0 ? Math.min(100, Math.round((collected * 100) / total)) : 0;
  return (
    <div className="mt-4 pt-3 border-t border-cizgi">
      <div className="flex items-baseline justify-between gap-3">
        <h3 className="etiket">{title}</h3>
        <span className="sayi font-bold text-[17px]">{tl(total)}</span>
      </div>
      <div className="mt-2 h-2.5 rounded-full bg-yuzey-2 overflow-hidden">
        <div className="h-full bg-basari rounded-full" style={{ width: `${pct}%` }} />
      </div>
      <div className="mt-1.5 flex justify-between text-[13px]">
        <span className="text-basari font-semibold">Sermayesine geçen {tl(collected)}</span>
        <span className="text-murekkep-2">Bekleyen {tl(total - collected)}</span>
      </div>
      <p className="text-[12px] text-murekkep-3 mt-1.5">{note}</p>
    </div>
  );
}

function DamageEditor({ vehicleId, parts, editable, onSaved }: {
  vehicleId: string; parts: Record<BodyPart, PartCondition>; editable: boolean; onSaved: (d: VehicleDetailAdmin) => void;
}) {
  const [draft, setDraft] = useState(parts);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const changed = (Object.keys(parts) as BodyPart[]).filter((p) => parts[p] !== draft[p]);

  const save = async () => {
    setSaving(true);
    setError(null);
    try {
      onSaved(await api.updateParts(vehicleId, Object.fromEntries(changed.map((p) => [p, draft[p]]))));
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div>
      <DamageMap parts={draft} editable={editable} onChange={(p, c) => setDraft((d) => ({ ...d, [p]: c }))} />
      {changed.length > 0 && (
        <div className="mt-4 flex items-center justify-between gap-2 rounded-lg bg-plaka-acik px-3 py-2">
          <span className="text-[14px] font-semibold text-plaka-koyu">{changed.length} parça değişti</span>
          <div className="flex gap-2">
            <Button variant="quiet" className="h-9" onClick={() => setDraft(parts)}>Geri al</Button>
            <Button className="h-9" onClick={save} disabled={saving}>Kaydet</Button>
          </div>
        </div>
      )}
      <div className="mt-2"><ErrorBox message={error} /></div>
    </div>
  );
}

function Card({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="kart p-4 md:p-5">
      <h2 className="font-cond font-bold text-[21px] tracking-tight pb-3 mb-4 border-b border-cizgi">{title}</h2>
      {children}
    </section>
  );
}

function ProfitInfo({ cents, label }: { cents: number; label?: string }) {
  return (
    <div className="min-w-0">
      <dt className="etiket">{cents >= 0 ? label ?? "Kâr" : "Zarar"}</dt>
      <dd className={`mt-1 sayi text-[21px] leading-tight font-bold ${cents >= 0 ? "text-basari" : "text-tehlike"}`}>{tl(Math.abs(cents))}</dd>
    </div>
  );
}

function ContactInfo({ label, contact, link = true }: { label: string; contact: ContactSummary | null; link?: boolean }) {
  return (
    <div className="min-w-0">
      <dt className="etiket">{label}</dt>
      <dd className="mt-1 truncate text-[16px] font-semibold">
        {contact ? (link ? <a href={`#/contacts/${contact.id}`} className="text-konsinye hover:underline">{contact.name}</a>
          : <span className="text-konsinye">{contact.name}</span>) : "—"}
      </dd>
    </div>
  );
}

function Info({ label, value, numeric = false, strong = false }: { label: string; value: string; numeric?: boolean; strong?: boolean }) {
  return (
    <div className="min-w-0">
      <dt className="etiket">{label}</dt>
      <dd className={`mt-1 truncate ${numeric ? "sayi text-[21px] leading-tight" : "text-[16px] text-murekkep"} ${strong ? "font-bold" : numeric ? "font-medium" : "font-semibold"}`}>{value}</dd>
    </div>
  );
}

// Konsinye araca cepten yapilan masraflar: sadece takip (para hareketi yok), silinebilir.
function PocketExpenseList({ items, onChange }: { items: PocketExpenseResponse[]; onChange: () => void }) {
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const remove = async (id: string) => {
    if (!window.confirm("Cepten masraf silinsin mi?")) return;
    setBusy(id);
    setError(null);
    try {
      await api.deletePocketExpense(id);
      onChange();
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setBusy(null);
    }
  };
  return (
    <div className="mt-3">
      <ErrorBox message={error} />
      <h4 className="etiket mb-1">Cepten</h4>
      <ul className="divide-y divide-cizgi">
        {items.map((p) => (
          <li key={p.id} className="flex items-center gap-3 py-2 text-[14px]">
            <span className="text-murekkep-2 w-[88px] shrink-0">{formatDate(p.date)}</span>
            <span className="min-w-0 flex-1 truncate">{p.categoryName ?? "—"}{p.description ? ` · ${p.description}` : ""}</span>
            <span className="sayi">{tl(p.amountCents)}</span>
            <Button variant="secondary" className="h-8 px-2" disabled={busy === p.id} onClick={() => remove(p.id)}>Sil</Button>
          </li>
        ))}
      </ul>
    </div>
  );
}
