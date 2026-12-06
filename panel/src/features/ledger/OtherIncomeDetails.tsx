// Donem karindaki "Diger kazanclar"in detayi: araca bagli olmayan kazanclar kategoriye gore, her biri tarih, aciklama ve
// paranin girdigi hesapla. Duzeltilen kazanc ve duzeltmesi gosterilmez (donem karinda da birbirini sifirlar).
import { api } from "../../api/galeri";
import { formatDate, tl } from "../../shared/format";
import type { LedgerEntryResponse } from "../../shared/types";
import { useLoad } from "../../shared/useLoad";
import { Empty, ErrorBox, Modal } from "../../shared/ui/Common";

export function OtherIncomeDetails({ from, to, onClose }: { from: string; to: string; onClose: () => void }) {
  const { data, error } = useLoad(() => api.otherIncomeEntries(from, to), [from, to]);
  const entries = (data ?? []).filter((e) => !e.corrected && e.correctedEntryId == null);
  const groups = group(entries);
  const total = entries.reduce((t, e) => t + signed(e), 0);

  return (
    <Modal title="Diğer kazançlar" open onClose={onClose}>
      <div className="space-y-4">
        <div className="flex items-baseline justify-between gap-3">
          <p className="text-[14px] text-murekkep-2">{formatDate(from)} – {formatDate(to)} · {entries.length} kazanç</p>
          <p className="sayi font-bold text-[22px] text-basari">{tl(total)}</p>
        </div>
        <ErrorBox message={error} />
        {data && entries.length === 0 && <Empty title="Bu dönemde araca bağlı olmayan kazanç yok" />}
        {groups.map((g) => (
          <section key={g.category} className="rounded-[14px] border border-cizgi overflow-hidden">
            <div className="flex items-baseline justify-between gap-3 px-4 py-2.5 bg-yuzey-2 border-b border-cizgi">
              <h3 className="font-semibold text-[15px] truncate">{g.category}</h3>
              <span className="sayi font-semibold text-[16px] text-basari shrink-0">{tl(g.totalCents)}</span>
            </div>
            <ul className="divide-y divide-cizgi">
              {g.entries.map((e) => (
                <li key={e.id} className="flex items-center justify-between gap-3 px-4 py-2.5">
                  <div className="min-w-0">
                    <p className="text-[14px] font-medium truncate">{e.description ?? "Açıklama yok"}</p>
                    <p className="text-[12.5px] text-murekkep-2">{formatDate(e.date)} · {e.target.name}{e.createdBy ? ` · ${e.createdBy}` : ""}</p>
                  </div>
                  <span className={`sayi font-semibold text-[16px] shrink-0 ${signed(e) >= 0 ? "text-basari" : "text-tehlike"}`}>
                    {signed(e) < 0 ? "−" : ""}{tl(Math.abs(signed(e)))}
                  </span>
                </li>
              ))}
            </ul>
          </section>
        ))}
      </div>
    </Modal>
  );
}

// Gelirler hesabindan cikan kazanc arti; ters yondeki (iade gibi) eksi
const signed = (e: LedgerEntryResponse) => (e.source.type === "INCOME" ? e.amountCents : -e.amountCents);

function group(entries: LedgerEntryResponse[]) {
  const map = new Map<string, LedgerEntryResponse[]>();
  for (const e of entries) {
    const key = e.category ?? "Kategorisiz";
    map.set(key, [...(map.get(key) ?? []), e]);
  }
  return [...map.entries()]
    .map(([category, list]) => ({ category, entries: list, totalCents: list.reduce((t, e) => t + signed(e), 0) }))
    .sort((a, b) => b.totalCents - a.totalCents);
}
