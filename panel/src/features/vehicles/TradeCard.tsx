// Aracin takasi (yonetici): verilen ve alinan araclar, takas degerleri, fark ve "Takasi geri al".
// Geri alma butunuyle: verilenler stoka doner, gelenler kaldirilir; takas gunu yapilan odemeler kendiliginden geri alinir.
import { useState } from "react";
import { api } from "../../api/galeri";
import { formatDate, STATUS, tl } from "../../shared/format";
import type { TradeItem } from "../../shared/types";
import { Plate } from "../../shared/ui/Plate";
import { errorMessage, useLoad } from "../../shared/useLoad";
import { Button, ErrorBox } from "../../shared/ui/Common";

export function TradeCard({ tradeId, vehicleId, onUndone }: {
  tradeId: string;
  vehicleId: string;
  onUndone: (vehicleRemoved: boolean) => void;   // bu arac takasla geldiyse geri almada kaldirilir
}) {
  const { data, error } = useLoad(() => api.trade(tradeId), [tradeId]);
  const [confirming, setConfirming] = useState(false);
  const [busy, setBusy] = useState(false);
  const [undoError, setUndoError] = useState<string | null>(null);

  const undo = async () => {
    setBusy(true);
    setUndoError(null);
    try {
      await api.undoTrade(tradeId);
      onUndone(data?.incoming.some((i) => i.vehicleId === vehicleId) ?? false);
    } catch (e) {
      setUndoError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <section className="kart p-4 md:p-5">
      <div className="flex items-center justify-between gap-3 pb-3 mb-4 border-b border-cizgi">
        <h2 className="font-cond font-bold text-[21px] tracking-tight">Takas</h2>
        {data && <span className="text-[13px] text-murekkep-2">{formatDate(data.tradeDate)} · {data.contact.name}</span>}
      </div>
      <ErrorBox message={error} />
      {data && (
        <div className="space-y-4">
          <Side title="Verdiklerimiz" items={data.outgoing} total={data.outgoingCents} current={vehicleId} />
          <Side title="Aldıklarımız" items={data.incoming} total={data.incomingCents} current={vehicleId} />
          <div className="flex items-baseline justify-between gap-3 border-t border-cizgi pt-3">
            <span className="text-[14px] text-murekkep-2">
              {data.differenceCents === 0 ? "Fark yok" : data.differenceCents > 0 ? `Farkı ${data.contact.name} öder` : "Farkı biz öderiz"}
            </span>
            <span className="sayi font-bold text-[18px]">{tl(Math.abs(data.differenceCents))}</span>
          </div>
          {data.differenceCents !== 0 && (
            <p className="text-[13px] text-murekkep-2 -mt-2">
              Fark {data.differenceCents > 0 ? "verilen aracın satış" : "gelen aracın alış"} ödeme planında takip edilir.
            </p>
          )}
          {data.description && <p className="text-[14px] whitespace-pre-line">{data.description}</p>}

          <div className="pt-3 border-t border-cizgi">
            <ErrorBox message={undoError} />
            {!confirming ? (
              <Button variant="danger" className="h-9" onClick={() => setConfirming(true)}>Takası geri al</Button>
            ) : (
              <div className="rounded-[12px] bg-tehlike-zemin border border-tehlike/20 p-3 flex flex-col sm:flex-row sm:items-center justify-between gap-2">
                <span className="text-[14px] text-tehlike font-semibold">
                  Verilen {data.outgoing.length} araç stoka döner, gelen {data.incoming.length} araç kaldırılır. Takas günü yapılan ödemeler de geri alınır.
                </span>
                <div className="flex gap-2 shrink-0">
                  <Button variant="quiet" className="h-9" onClick={() => setConfirming(false)}>Vazgeç</Button>
                  <Button variant="danger" className="h-9" onClick={undo} disabled={busy}>Evet, geri al</Button>
                </div>
              </div>
            )}
          </div>
        </div>
      )}
    </section>
  );
}

function Side({ title, items, total, current }: { title: string; items: TradeItem[]; total: number; current: string }) {
  return (
    <div>
      <div className="flex items-baseline justify-between gap-2 mb-1.5">
        <p className="etiket">{title}</p>
        <span className="sayi text-[14px] text-murekkep-2">{tl(total)}</span>
      </div>
      <ul className="space-y-1.5">
        {items.map((i) => (
          <li key={i.vehicleId} className="flex items-center justify-between gap-2 text-[14px]">
            <a href={`#/vehicles/${i.vehicleId}`} aria-current={i.vehicleId === current ? "page" : undefined}
              className={`flex items-center gap-2 min-w-0 hover:text-murekkep ${i.vehicleId === current ? "font-semibold" : ""}`}>
              <Plate plate={i.plate} size="sm" />
              <span className="truncate">{i.make} {i.model}</span>
              {i.status !== "IN_STOCK" && <span className="text-[12px] text-murekkep-3 shrink-0">{STATUS[i.status]}</span>}
            </a>
            <span className="sayi font-semibold shrink-0">{tl(i.valueCents)}</span>
          </li>
        ))}
      </ul>
    </div>
  );
}
