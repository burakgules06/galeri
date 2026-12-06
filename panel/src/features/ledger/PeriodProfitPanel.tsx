// Donem Havuz kari (MIMARI §5): galeri araci kari + ortak aractaki Havuz payi + konsinye komisyonu - genel giderler.
// Kar dagitimi yok: galeri aracinin kari dukkan sahibinin, ortak aracin ortak payi satis aninda sermayedara yazilir.
import { useState } from "react";
import { api } from "../../api/galeri";
import { addDaysIso, formatDate, shortDate, tl, todayIso } from "../../shared/format";
import type { PeriodProfit, PersonProfit } from "../../shared/types";
import { useLoad } from "../../shared/useLoad";
import { Empty, ErrorBox, Field, inputClass, Modal, Segment } from "../../shared/ui/Common";
import { OtherIncomeDetails } from "./OtherIncomeDetails";
import { Plate } from "../../shared/ui/Plate";
import { StatTile } from "../../shared/ui/StatTile";
import { OwnershipBadge } from "../vehicles/OwnershipBadge";

type Preset = "month" | "lastMonth" | "quarter" | "year" | "custom";

function range(preset: Exclude<Preset, "custom">): [string, string] {
  const today = todayIso();
  const [y, m] = today.split("-").map(Number);
  const iso = (yy: number, mm: number, dd: number) => `${yy}-${String(mm).padStart(2, "0")}-${String(dd).padStart(2, "0")}`;
  const monthEnd = (yy: number, mm: number) => addDaysIso(mm === 12 ? iso(yy + 1, 1, 1) : iso(yy, mm + 1, 1), -1);
  switch (preset) {
    case "month": return [iso(y, m, 1), monthEnd(y, m)];
    case "lastMonth": return m === 1 ? [iso(y - 1, 12, 1), monthEnd(y - 1, 12)] : [iso(y, m - 1, 1), monthEnd(y, m - 1)];
    case "quarter": {
      const q = Math.floor((m - 1) / 3) * 3 + 1;
      return [iso(y, q, 1), monthEnd(y, q + 2)];
    }
    case "year": return [iso(y, 1, 1), iso(y, 12, 31)];
  }
}

export function PeriodProfitPanel() {
  const [preset, setPreset] = useState<Preset>("year");
  const [[from, to], setPeriod] = useState<[string, string]>(() => range("year"));
  const { data, error } = useLoad(() => api.periodProfit(from, to), [from, to]);
  const [details, setDetails] = useState(false);   // "Diger kazanclar" detayi
  const [people, setPeople] = useState(false);     // net karin kisi kisi dokumu

  const choose = (p: Preset) => {
    setPreset(p);
    if (p !== "custom") setPeriod(range(p));
  };

  return (
    <div className="space-y-4">
      <section className="kart p-4 md:p-5 flex flex-wrap items-end gap-3">
        <Field label="Dönem">
          <Segment<Preset> value={preset} onChange={choose} options={[
            { value: "month", label: "Bu ay" }, { value: "lastMonth", label: "Geçen ay" }, { value: "quarter", label: "Bu çeyrek" },
            { value: "year", label: "Bu yıl" }, { value: "custom", label: "Tarih seç" },
          ]} />
        </Field>
        {preset === "custom" && (
          <div className="flex items-end gap-2">
            <Field label="Başlangıç"><input type="date" className={inputClass} value={from} onChange={(e) => setPeriod([e.target.value, to])} /></Field>
            <Field label="Bitiş"><input type="date" className={inputClass} value={to} onChange={(e) => setPeriod([from, e.target.value])} /></Field>
          </div>
        )}
        <p className="text-[13px] text-murekkep-2 ml-auto">{formatDate(from)} – {formatDate(to)}</p>
      </section>

      <ErrorBox message={error} />
      {data && <ProfitSummary p={data} onOtherIncomes={() => setDetails(true)} onPeople={() => setPeople(true)} />}
      {details && <OtherIncomeDetails from={from} to={to} onClose={() => setDetails(false)} />}
      {people && data && <PeopleProfit people={data.people} from={from} to={to} onClose={() => setPeople(false)} />}
      {data && <SoldList p={data} />}
    </div>
  );
}

function ProfitSummary({ p, onOtherIncomes, onPeople }: { p: PeriodProfit; onOtherIncomes: () => void; onPeople: () => void }) {
  return (
    <>
      <div className="grid grid-cols-2 lg:grid-cols-5 gap-3">
        <StatTile label="Araç kârı" value={tl(p.vehicleProfitCents)} tone={p.vehicleProfitCents >= 0 ? "positive" : "negative"}
          sub={`${p.vehicles.filter((v) => v.ownership === "DEALER").length} galeri aracı · ${p.vehicles.filter((v) => v.ownership === "CO_OWNED").length} ortak araç Havuz payı`} />
        {/* Komisyon ayri satir: sermaye karina girip girmeyecegi acik soru (MIMARI §13) */}
        <StatTile label="Konsinye komisyonu" value={tl(p.commissionCents)} tone={p.commissionCents > 0 ? "positive" : "neutral"}
          sub={`${p.vehicles.filter((v) => v.ownership === "CONSIGNMENT").length} konsinye satış`} />
        <StatTile label="Diğer kazançlar" value={tl(p.otherIncomeCents)} tone={p.otherIncomeCents > 0 ? "positive" : "neutral"}
          onClick={p.otherIncomes.length ? onOtherIncomes : undefined} actionLabel="Diğer kazançların detayı"
          sub={p.otherIncomes.length ? p.otherIncomes.slice(0, 2).map((i) => i.category ?? "Diğer").join(", ") + (p.otherIncomes.length > 2 ? "…" : "") : "Araca bağlı olanlar araç kârında"} />
        <StatTile label="Genel giderler" value={tl(p.generalExpenseCents)} tone={p.generalExpenseCents > 0 ? "negative" : "neutral"}
          />
        <StatTile label={p.netCents >= 0 ? "Net kâr" : "Net zarar"} value={tl(Math.abs(p.netCents))} tone={p.netCents >= 0 ? "positive" : "negative"}
          onClick={p.people.length ? onPeople : undefined} actionLabel="Kişi kişi kâr"
          sub={p.people.length > 1 ? `Kişi kişi: ${p.people.length} kişi` : undefined} />
      </div>

      {p.otherIncomes.length > 0 && (
        <section className="kart p-4 md:p-5">
          <div className="flex items-baseline justify-between gap-3 mb-2">
            <h2 className="etiket">Diğer kazançlar</h2>
            <button type="button" onClick={onOtherIncomes} className="text-[14px] font-semibold text-plaka hover:underline">Tek tek gör</button>
          </div>
          <ul className="divide-y divide-cizgi">
            {p.otherIncomes.map((i) => (
              <li key={i.category ?? "-"} className="flex items-baseline justify-between gap-3 py-2">
                <span className="text-[15px] font-semibold truncate">{i.category ?? "Kategorisiz"}</span>
                <span className="sayi font-semibold text-[17px] text-basari shrink-0">{tl(i.amountCents)}</span>
              </li>
            ))}
          </ul>
        </section>
      )}
    </>
  );
}

// Donemin kari kisi kisi ("Net kar" kartina tiklayinca): dukkan sahibi galerinin net karini, ortaklar donemde satilan ortak
// araclardaki paylarini alir
function PeopleProfit({ people, from, to, onClose }: { people: PersonProfit[]; from: string; to: string; onClose: () => void }) {
  const total = people.reduce((t, p) => t + p.profitCents, 0);
  return (
    <Modal title="Kişi kişi kâr" open onClose={onClose} size="xl">
      <div className="space-y-4">
        <div className="flex items-baseline justify-between gap-3">
          <p className="text-[14px] text-murekkep-2">{formatDate(from)} – {formatDate(to)}</p>
          <span className="text-[13px] text-murekkep-2">Toplam <span className="sayi font-semibold text-murekkep">{tl(total)}</span></span>
        </div>
        <div className="grid gap-3 md:grid-cols-2 xl:grid-cols-3">
          {people.map((p) => <PersonCard key={p.userId} p={p} />)}
        </div>
      </div>
    </Modal>
  );
}

const SHOWN = 4;

function PersonCard({ p }: { p: PersonProfit }) {
  const [all, setAll] = useState(false);
  const list = all ? p.vehicles : p.vehicles.slice(0, SHOWN);
  return (
    <div className="rounded-[14px] border border-cizgi p-4 flex flex-col min-w-0">
      <div className="flex items-center justify-between gap-2">
        <p className="font-semibold text-[16px] truncate">{p.name}</p>
        <span className={`shrink-0 text-[12px] font-semibold px-2 py-0.5 rounded-full ${p.owner ? "bg-plaka-acik text-plaka" : "bg-ortakli-zemin text-ortakli"}`}>
          {p.owner ? "Dükkân sahibi" : "Ortak"}
        </span>
      </div>
      <p className={`sayi font-bold text-[26px] leading-tight mt-2 ${p.profitCents >= 0 ? "text-basari" : "text-tehlike"}`}>
        {p.profitCents < 0 ? "−" : ""}{tl(Math.abs(p.profitCents))}
      </p>
      <p className="text-[12.5px] text-murekkep-2 mt-0.5">
        {p.owner ? "Galerinin net kârı: araçlar, komisyon ve diğer kazançlar, genel giderler düşülmüş"
          : `${p.vehicles.length} ortak araçtan kâr payı`}
      </p>
      {p.vehicles.length > 0 && (
        <ul className="mt-3 pt-2 border-t border-cizgi space-y-1.5">
          {list.map((v) => (
            <li key={v.vehicle.id}>
              <a href={`#/vehicles/${v.vehicle.id}`} className="flex items-center gap-2 text-[14px] hover:text-murekkep">
                <Plate plate={v.vehicle.plate} size="sm" />
                <span className="grow min-w-0 truncate text-murekkep-2">{v.vehicle.make} {v.vehicle.model}</span>
                <span className={`sayi font-semibold shrink-0 ${v.profitCents >= 0 ? "" : "text-tehlike"}`}>
                  {v.profitCents < 0 ? "−" : ""}{tl(Math.abs(v.profitCents))}
                </span>
              </a>
            </li>
          ))}
          {p.vehicles.length > SHOWN && (
            <li>
              <button type="button" onClick={() => setAll(!all)} className="text-[13px] font-semibold text-plaka hover:underline">
                {all ? "Daha az göster" : `${p.vehicles.length - SHOWN} araç daha`}
              </button>
            </li>
          )}
        </ul>
      )}
    </div>
  );
}

function SoldList({ p }: { p: PeriodProfit }) {
  return (
    <section className="kart overflow-hidden">
      <h2 className="font-cond font-bold text-[21px] tracking-tight px-4 md:px-5 pt-4 pb-3 border-b border-cizgi">Dönemde satılan araçlar</h2>
      {p.vehicles.length === 0
        ? <Empty title="Bu dönemde satış yok" />
        : (
          <ul className="divide-y divide-cizgi">
            {p.vehicles.map((v) => (
              <li key={v.vehicle.id}>
                <a href={`#/vehicles/${v.vehicle.id}`} className="flex flex-wrap items-center gap-x-3 gap-y-1 px-4 md:px-5 py-3 hover:bg-yuzey-2">
                  <span className="w-14 shrink-0 text-[13px] font-medium text-murekkep-2">{shortDate(v.saleDate)}</span>
                  <Plate plate={v.vehicle.plate} size="sm" />
                  <span className="grow min-w-0 truncate font-semibold">{v.vehicle.make} <span className="font-medium text-murekkep-2">{v.vehicle.model}</span></span>
                  <OwnershipBadge ownership={v.ownership} />
                  <span className="text-right w-36">
                    <span className={`block sayi font-semibold text-[17px] ${v.profitCents >= 0 ? "text-basari" : "text-tehlike"}`}>
                      {v.profitCents < 0 ? "−" : ""}{tl(Math.abs(v.profitCents))}
                    </span>
                    <span className="block text-[12px] text-murekkep-3">
                      {v.ownership === "CONSIGNMENT" ? "komisyon" : `satış ${tl(v.salePriceCents)}`}
                    </span>
                  </span>
                </a>
              </li>
            ))}
          </ul>
        )}
    </section>
  );
}
