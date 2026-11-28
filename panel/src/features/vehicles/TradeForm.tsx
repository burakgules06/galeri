// Takas: ayni kisiyle ayni gun stoktan arac(lar) verip arac(lar) almak, tek kayitla.
// Solda kisi, verdiklerimiz (stoktan, takas degeriyle), aldiklarimiz (kisa arac bilgisi, takas degeri, sahiplik) ve fark plani;
// sagda yapiskan ozet. Takasla kapanan kisim otomatik (iki tarafin kucugu); fark bugunku odeme yontemleriyle:
// verdiklerimiz fazlaysa kisi oder (satis gibi), aldiklarimiz fazlaysa biz oderiz (alis gibi).
// Gelen aracin hasar, fotograf, donanim ve tramer bilgisi sonra arac sayfasindan girilir.
import { useState, type FormEvent } from "react";
import { api } from "../../api/galeri";
import { formatDate, formatNumber, formatPlate, FUEL, tl, tlToCents, todayIso, TRANSMISSION } from "../../shared/format";
import type {
  ContactResponse, ContactSummary, Fuel, TradeResponse, Transmission, VehicleRequest, VehicleSummary,
} from "../../shared/types";
import { Plate } from "../../shared/ui/Plate";
import { errorMessage, useLoad } from "../../shared/useLoad";
import { Button, ErrorBox, Field, inputClass, Modal, Segment } from "../../shared/ui/Common";
import { NumberInput } from "../../shared/ui/NumberInput";
import { ContactPicker } from "../contacts/ContactPicker";
import { rowProblem, toRequest, usePlan } from "../payments/plan";
import { PlanBuilder } from "../payments/PlanBuilder";
import { MakeModelPicker } from "./MakeModelPicker";
import type { MakeModelValue } from "./makeModel";
import { CoOwnersEditor } from "./CoOwnersEditor";
import { initialOwners, ownersProblem, toShareRequests, type OwnerRow } from "./coOwners";

interface Props {
  open: boolean;
  onClose: () => void;
  onSaved: (t: TradeResponse) => void;
  initialVehicle?: VehicleSummary | { id: string; plate: string; make: string; model: string; purchaseDate: string };
}

export function TradeForm(props: Props) {
  return props.open ? <TradeFormContent {...props} /> : null;
}

interface OutRow { id: string; plate: string; make: string; model: string; purchaseDate: string; valueText: string }

interface InDraft {
  key: number;
  plate: string;
  makeModel: MakeModelValue | null;
  year: string;
  fuel: Fuel;
  transmission: Transmission;
  mileage: string;
  color: string;
  valueText: string;
  officialText: string;
  ownership: "DEALER" | "CO_OWNED";
  owners: OwnerRow[];
  profitDiffers: boolean;
}

let draftKey = 0;
const newDraft = (): InDraft => ({
  key: ++draftKey, plate: "", makeModel: null, year: "", fuel: "DIESEL", transmission: "MANUAL", mileage: "", color: "",
  valueText: "", officialText: "", ownership: "DEALER", owners: initialOwners(), profitDiffers: false,
});

const centsOf = (t: string) => { const c = tlToCents(t); return c != null && !Number.isNaN(c) ? c : 0; };
const NO_SHOP_CUT = { enabled: false, type: "RATE" as const, rate: "", fixed: "" };

function TradeFormContent({ onClose, onSaved, initialVehicle }: Props) {
  const [date, setDate] = useState(todayIso());
  const [contact, setContact] = useState<ContactSummary | null>(null);
  const [handledBy, setHandledBy] = useState("");
  const [description, setDescription] = useState("");
  const [outs, setOuts] = useState<OutRow[]>(() => initialVehicle
    ? [{ id: initialVehicle.id, plate: initialVehicle.plate, make: initialVehicle.make, model: initialVehicle.model,
        purchaseDate: initialVehicle.purchaseDate, valueText: "" }]
    : []);
  const [ins, setIns] = useState<InDraft[]>(() => [newDraft()]);
  const [picking, setPicking] = useState(!initialVehicle);
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [extraContacts, setExtraContacts] = useState<ContactResponse[]>([]);

  const contacts = useLoad(() => api.contacts(), []);
  const staff = useLoad(() => api.staff(), []);
  const accounts = useLoad(() => api.accounts(), []);
  const partners = useLoad(() => api.partners(), []);
  const stock = useLoad(() => api.vehicles("", "IN_STOCK"), []);
  const allContacts = [...extraContacts, ...(contacts.data ?? [])];
  const ownerId = (partners.data ?? []).find((p) => p.owner)?.userId ?? "";

  const outTotal = outs.reduce((t, o) => t + centsOf(o.valueText), 0);
  const inTotal = ins.reduce((t, d) => t + centsOf(d.valueText), 0);
  const diff = outTotal - inTotal;               // arti: kisi oder, eksi: biz oderiz
  const covered = Math.min(outTotal, inTotal);   // takasla kapanan
  const theyPay = diff > 0;
  const cashAccount = (accounts.data?.find((a) => a.type === "CASH") ?? accounts.data?.[0])?.id ?? "";
  const plan = usePlan({ priceCents: Math.abs(diff), date, defaultAccount: cashAccount });
  const rows = diff === 0 ? [] : plan.rows;
  const planned = rows.reduce((t, r) => t + (r.amountCents > 0 ? r.amountCents : 0), 0);
  const paidNow = rows.reduce((t, r) => t + (r.paidNow && r.amountCents > 0 ? r.amountCents : 0), 0);
  const remaining = Math.abs(diff) - planned;
  const name = contact?.name ?? "Karşı taraf";
  const beforePurchase = outs.find((o) => date < o.purchaseDate);

  const inProblem = (d: InDraft): string | null => {
    if (!d.plate.trim()) return "Gelen aracın plakasını yaz";
    if (!d.makeModel?.ready) return "Gelen aracın marka / modelini seç";
    if (d.makeModel.needsCatalogConsent) return "Listede olmayan marka / model için kataloğa eklemeyi onayla";
    const year = Number(d.year);
    if (!Number.isInteger(year) || year < 1950 || year > 2100) return "Gelen aracın model yılını yaz";
    if (!d.mileage.trim()) return "Gelen aracın kilometresini yaz";
    if (centsOf(d.valueText) <= 0) return "Gelen aracın takas değerini yaz";
    if (d.ownership === "CO_OWNED") return ownersProblem(d.owners, d.profitDiffers, centsOf(d.valueText), NO_SHOP_CUT);
    return null;
  };

  const blocker = !contact ? "Takas yapılan kişiyi seç"
    : outs.length === 0 ? "Verdiğimiz aracı ekle"
    : outs.some((o) => centsOf(o.valueText) <= 0) ? "Verdiğimiz aracın takas değerini yaz"
    : beforePurchase ? `${beforePurchase.plate} alış tarihi ${formatDate(beforePurchase.purchaseDate)}; takas bundan önce olamaz`
    : ins.map(inProblem).find((p) => p != null)
      ?? (diff === 0 ? null
        : plan.mode == null ? "Farkın ödeme şeklini seç"
        : plan.problem ?? (rows.some((r) => rowProblem(r)) ? "Fark planındaki satırları tamamla" : remaining !== 0 ? "Fark planında kalan 0 olmalı" : null));

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    if (blocker) return setError(blocker);
    setSaving(true);
    setError(null);
    try {
      const incoming: VehicleRequest[] = ins.map((d) => ({
        plate: d.plate, make: d.makeModel!.make, model: d.makeModel!.model, modelYear: Number(d.year), fuel: d.fuel,
        transmission: d.transmission, mileageKm: Number(d.mileage.replace(/\./g, "")), color: d.color.trim() || null,
        tramerCents: null, notes: null, importStatus: null, inspectionValidUntil: null,
        purchaseDate: date, sellerId: contact!.id, boughtById: handledBy || null,
        actualPurchaseCents: centsOf(d.valueText), officialPurchaseCents: d.officialText.trim() ? centsOf(d.officialText) : null,
        purchaseAccountId: null, purchasePlan: null, ownership: d.ownership, consignorId: null,
        commissionType: null, commissionRateBp: null, commissionCents: null,
        shares: d.ownership === "CO_OWNED" ? toShareRequests(d.owners, d.profitDiffers, ownerId) : null,
        addToCatalog: d.makeModel!.addToCatalog, catalogModel: d.makeModel!.catalogModel,
        shopCutType: null, shopCutRateBp: null, shopCutCents: null,
      }));
      onSaved(await api.addTrade({
        tradeDate: date, contactId: contact!.id, handledById: handledBy || null,
        outgoing: outs.map((o) => ({ vehicleId: o.id, valueCents: centsOf(o.valueText) })),
        incoming, difference: rows.map(toRequest), description: description.trim() || null,
      }));
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const updateIn = (key: number, change: Partial<InDraft>) => setIns((list) => list.map((d) => (d.key === key ? { ...d, ...change } : d)));

  return (
    <Modal title="Takas" open onClose={onClose} size="xl"
      footer={
        <div className="w-full flex flex-wrap items-center justify-between gap-3">
          <p className={`text-[14px] min-h-5 ${blocker ? "text-murekkep-2" : "text-basari font-semibold"}`}>{blocker ?? "Kaydetmeye hazır"}</p>
          <div className="flex gap-2">
            <Button variant="secondary" type="button" onClick={onClose}>Vazgeç</Button>
            <Button type="submit" form="trade-form" disabled={saving || blocker != null}>{saving ? "Kaydediliyor…" : "Takası kaydet"}</Button>
          </div>
        </div>
      }>
      <form id="trade-form" onSubmit={submit} className="grid gap-6 md:grid-cols-[minmax(0,1fr)_300px] md:items-start">
        <div className="space-y-6 min-w-0">
          <ErrorBox message={error} />

          <section className="grid gap-x-4 gap-y-3 sm:grid-cols-2">
            <Field label="Takas yapılan kişi">
              <ContactPicker contacts={allContacts} selected={contact} onSelect={setContact}
                onCreated={(c) => setExtraContacts((l) => [c, ...l])} placeholder="İsim yaz ya da seç" />
            </Field>
            <Field label="Takas tarihi">
              <input type="date" className={`${inputClass} ${beforePurchase ? "border-tehlike" : ""}`} value={date}
                onChange={(e) => setDate(e.target.value)} required />
            </Field>
            <Field label="Takası yapan çalışan">
              <select className={inputClass} value={handledBy} onChange={(e) => setHandledBy(e.target.value)}>
                <option value="">Seçilmedi</option>
                {(staff.data ?? []).map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
              </select>
            </Field>
            <Field label="Not">
              <input className={inputClass} value={description} maxLength={500} onChange={(e) => setDescription(e.target.value)} placeholder="İsteğe bağlı" />
            </Field>
          </section>

          <section className="space-y-2">
            <h3 className="font-cond font-semibold text-[18px]">Verdiklerimiz <span className="text-murekkep-3 font-medium text-[15px]">stoktan</span></h3>
            {outs.map((o) => (
              <div key={o.id} className="grid grid-cols-[1fr_140px_36px] md:grid-cols-[1fr_170px_36px] gap-2 items-center">
                <span className="flex items-center gap-2 min-w-0"><Plate plate={o.plate} size="sm" /><span className="truncate">{o.make} {o.model}</span></span>
                <NumberInput className={`${inputClass} sayi`} value={o.valueText} aria-label={`${o.plate} takas değeri`} placeholder="Takas değeri"
                  preview={false} onValueChange={(t) => setOuts((list) => list.map((x) => (x.id === o.id ? { ...x, valueText: t } : x)))} />
                <RemoveButton label="Araçtan çıkar" onClick={() => setOuts((list) => list.filter((x) => x.id !== o.id))} />
              </div>
            ))}
            {picking ? (
              <select className={inputClass} autoFocus={outs.length > 0} defaultValue="" aria-label="Verilecek araç" onChange={(e) => {
                const v = (stock.data ?? []).find((x) => x.id === e.target.value);
                if (v) setOuts((list) => [...list, { id: v.id, plate: v.plate, make: v.make, model: v.model, purchaseDate: v.purchaseDate, valueText: "" }]);
                setPicking(false);
              }}>
                <option value="" disabled>{stock.data ? "Stoktan araç seç" : "Yükleniyor…"}</option>
                {(stock.data ?? []).filter((x) => !outs.some((o) => o.id === x.id))
                  .map((x) => <option key={x.id} value={x.id}>{x.plate} · {x.make} {x.model}</option>)}
              </select>
            ) : (
              <Button type="button" variant="quiet" className="text-plaka -ml-2" onClick={() => setPicking(true)}>+ Stoktan araç ekle</Button>
            )}
          </section>

          <section className="space-y-3">
            <h3 className="font-cond font-semibold text-[18px]">Aldıklarımız <span className="text-murekkep-3 font-medium text-[15px]">stoğa girer</span></h3>
            {ins.map((d, k) => (
              <div key={d.key} className="rounded-[14px] border border-cizgi p-3 md:p-4 space-y-3">
                <div className="flex items-center justify-between gap-2">
                  <p className="etiket">Gelen araç {ins.length > 1 ? k + 1 : ""}</p>
                  {ins.length > 1 && <RemoveButton label="Gelen aracı çıkar" onClick={() => setIns((list) => list.filter((x) => x.key !== d.key))} />}
                </div>
                <div className="grid gap-x-3 gap-y-3 sm:grid-cols-2">
                  <Field label="Plaka">
                    <input className={`${inputClass} font-cond font-bold tracking-[0.06em] text-[18px]`} value={d.plate} autoCapitalize="characters"
                      onChange={(e) => updateIn(d.key, { plate: formatPlate(e.target.value) })} placeholder="34 ABC 123" />
                  </Field>
                  <Field label="Takas değeri">
                    <NumberInput className={`${inputClass} sayi text-[19px] font-semibold`} value={d.valueText}
                      onValueChange={(t) => updateIn(d.key, { valueText: t })} placeholder="600.000" />
                  </Field>
                </div>
                <MakeModelPicker initial={null} onChange={(mm) => updateIn(d.key, { makeModel: mm })} />
                <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
                  <Field label="Model yılı">
                    <input className={inputClass} value={d.year} inputMode="numeric" placeholder="2019"
                      onChange={(e) => updateIn(d.key, { year: e.target.value.replace(/\D/g, "").slice(0, 4) })} />
                  </Field>
                  <Field label="Kilometre">
                    <input className={inputClass} value={d.mileage} inputMode="numeric" placeholder="120.000"
                      onChange={(e) => { const n = e.target.value.replace(/\D/g, "").slice(0, 7); updateIn(d.key, { mileage: n ? formatNumber(Number(n)) : "" }); }} />
                  </Field>
                  <Field label="Yakıt">
                    <select className={inputClass} value={d.fuel} onChange={(e) => updateIn(d.key, { fuel: e.target.value as Fuel })}>
                      {(Object.keys(FUEL) as Fuel[]).map((f) => <option key={f} value={f}>{FUEL[f]}</option>)}
                    </select>
                  </Field>
                  <Field label="Vites">
                    <select className={inputClass} value={d.transmission} onChange={(e) => updateIn(d.key, { transmission: e.target.value as Transmission })}>
                      {(Object.keys(TRANSMISSION) as Transmission[]).map((t) => <option key={t} value={t}>{TRANSMISSION[t]}</option>)}
                    </select>
                  </Field>
                </div>
                <div className="grid gap-x-3 gap-y-3 sm:grid-cols-2">
                  <Field label="Renk"><input className={inputClass} value={d.color} onChange={(e) => updateIn(d.key, { color: e.target.value })} placeholder="Beyaz" /></Field>
                  <Field label="Resmi alış bedeli" hint="Boşsa takas değeri yazılır.">
                    <NumberInput className={`${inputClass} sayi`} value={d.officialText} onValueChange={(t) => updateIn(d.key, { officialText: t })} placeholder="Takas değeri" />
                  </Field>
                </div>
                <Field label="Sahiplik">
                  <Segment<"DEALER" | "CO_OWNED"> value={d.ownership} onChange={(o) => updateIn(d.key, { ownership: o })}
                    options={[{ value: "DEALER", label: "Galeri" }, { value: "CO_OWNED", label: "Ortaklı" }]} />
                </Field>
                {d.ownership === "CO_OWNED" && (
                  <CoOwnersEditor rows={d.owners} onRows={(owners) => updateIn(d.key, { owners })} profitDiffers={d.profitDiffers}
                    onProfitDiffers={(profitDiffers) => updateIn(d.key, { profitDiffers })} priceCents={centsOf(d.valueText)}
                    partners={partners.data ?? []} boundHere={{}} />
                )}
              </div>
            ))}
            <Button type="button" variant="quiet" className="text-plaka -ml-2" onClick={() => setIns((list) => [...list, newDraft()])}>+ Gelen araç ekle</Button>
            <p className="text-[13px] text-murekkep-2">Hasar durumu, fotoğraf, donanım ve tramer kaydettikten sonra aracın sayfasından girilir.</p>
          </section>

          <section className="space-y-3">
            <h3 className="font-cond font-semibold text-[18px]">Fark</h3>
            {outTotal === 0 || inTotal === 0 ? (
              <p className="text-[14px] text-murekkep-2">Takas değerlerini yazınca fark burada hesaplanır.</p>
            ) : diff === 0 ? (
              <p className="text-[14px] font-semibold text-basari">Fark yok: araçlar birbirini tam karşılıyor.</p>
            ) : (
              <>
                <p className="text-[15px]">
                  <span className="sayi font-bold">{tl(Math.abs(diff))}</span>{" "}
                  {theyPay ? <>farkı <span className="font-semibold">{name}</span> öder.</> : <>farkı biz öderiz.</>}
                </p>
                <PlanBuilder plan={plan} baseCents={Math.abs(diff)} accounts={accounts.data ?? []}
                  organizations={theyPay ? allContacts.filter((c) => c.type === "ORGANIZATION") : []}
                  onOrgCreated={(c) => setExtraContacts((l) => [c, ...l])}
                  modes={theyPay ? ["CASH", "PROMISSORY_NOTE", "CHEQUE", "OPEN_ACCOUNT", "INSTITUTION", "CREDIT_CARD", "MIXED"]
                    : ["CASH", "PROMISSORY_NOTE", "CHEQUE", "OPEN_ACCOUNT", "CREDIT_CARD", "MIXED"]}
                  methods={theyPay ? ["CASH", "TRANSFER", "CREDIT_CARD", "PROMISSORY_NOTE", "CHEQUE", "OPEN_ACCOUNT", "INSTITUTION"]
                    : ["CASH", "TRANSFER", "CREDIT_CARD", "PROMISSORY_NOTE", "CHEQUE", "OPEN_ACCOUNT"]}
                  nowLabel={theyPay ? "Şimdi alındı" : "Şimdi ödendi"}
                  downLabel={theyPay ? "Peşinat (şimdi alınır)" : "Peşinat (şimdi ödenir)"}
                  downAccountLabel={theyPay ? "Peşinat nereye" : "Peşinat nereden"} />
              </>
            )}
          </section>
        </div>

        <aside className="md:sticky md:top-0 rounded-[14px] border border-cizgi bg-yuzey-2 p-4 space-y-4">
          <dl className="space-y-2 text-[14px]">
            <SummaryLine label={`Verdiklerimiz${outs.length > 1 ? ` (${outs.length})` : ""}`} cents={outTotal} />
            <SummaryLine label={`Aldıklarımız${ins.length > 1 ? ` (${ins.length})` : ""}`} cents={inTotal} />
            <SummaryLine label="Takasla kapanan" cents={covered} />
          </dl>
          <div className="border-t border-cizgi pt-3">
            <p className="etiket">Fark</p>
            <p className={`sayi font-bold text-[26px] leading-tight mt-1 ${diff === 0 ? "text-murekkep-3" : ""}`}>{tl(Math.abs(diff))}</p>
            <p className="text-[13px] text-murekkep-2 mt-0.5">{diff === 0 ? "Fark yok" : theyPay ? `${name} öder` : `Biz öderiz`}</p>
          </div>
          {diff !== 0 && (
            <dl className="space-y-2 text-[14px] border-t border-cizgi pt-3">
              <SummaryLine label={theyPay ? "Şimdi alınan" : "Şimdi ödenen"} cents={paidNow} tone={theyPay ? "text-basari" : ""} />
              <SummaryLine label="Vadeli" cents={planned - paidNow} />
              <SummaryLine label="Kalan" cents={remaining} strong
                tone={remaining === 0 ? "text-basari" : remaining < 0 ? "text-tehlike" : "text-uyari"} />
            </dl>
          )}
          <p className="text-[12.5px] text-murekkep-2 border-t border-cizgi pt-3">
            Verdiklerimiz satılmış, aldıklarımız stoğa girmiş olur. Kişinin carisinde sadece fark kalır; takas sonra bütünüyle geri alınabilir.
          </p>
        </aside>
      </form>
    </Modal>
  );
}

function RemoveButton({ label, onClick }: { label: string; onClick: () => void }) {
  return (
    <button type="button" aria-label={label} onClick={onClick}
      className="basilir w-9 h-9 rounded-lg hover:bg-yuzey-2 grid place-items-center text-murekkep-3">
      <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round"><path d="M6 6l12 12M18 6L6 18" /></svg>
    </button>
  );
}

function SummaryLine({ label, cents, tone = "", strong = false }: { label: string; cents: number; tone?: string; strong?: boolean }) {
  return (
    <div className="flex items-baseline justify-between gap-3">
      <dt className="text-murekkep-2">{label}</dt>
      <dd className={`sayi whitespace-nowrap ${strong ? "font-bold text-[18px]" : "text-[16px]"} ${tone}`}>{tl(cents)}</dd>
    </div>
  );
}
