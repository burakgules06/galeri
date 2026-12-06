// KPI karesi: ust etiket, buyuk sayi, alt satir. Renk sadece anlam tasiyorsa (alacak yesil, verecek kirmizi).
import type { ReactNode } from "react";

type Tone = "neutral" | "positive" | "negative" | "brand";

const VALUE: Record<Tone, string> = {
  neutral: "text-murekkep",
  positive: "text-basari",
  negative: "text-tehlike",
  brand: "text-plaka",
};

const DOT: Record<Tone, string> = {
  neutral: "bg-murekkep-3",
  positive: "bg-basari-canli",
  negative: "bg-tehlike-canli",
  brand: "bg-seri-1",
};

// onClick verilirse kare tiklanir (detay acar): sag ustte ok, uzerine gelince zemin.
export function StatTile({ label, value, sub, tone = "neutral", children, onClick, actionLabel }: {
  label: string; value: ReactNode; sub?: ReactNode; tone?: Tone; children?: ReactNode;
  onClick?: () => void; actionLabel?: string;
}) {
  const body = (
    <>
      <p className="etiket flex items-center gap-1.5">
        <span className={`w-1.5 h-1.5 rounded-full ${DOT[tone]}`} />{label}
        {onClick && (
          <svg className="ml-auto text-murekkep-3" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor"
            strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" aria-hidden><path d="M9 6l6 6-6 6" /></svg>
        )}
      </p>
      <p className={`sayi font-bold text-[28px] md:text-[32px] leading-none tracking-tight mt-2.5 truncate ${VALUE[tone]}`}>{value}</p>
      {sub && <div className="text-[13px] text-murekkep-2 mt-1.5">{sub}</div>}
      {children && <div className="mt-3">{children}</div>}
    </>
  );
  if (onClick) {
    return (
      <button type="button" onClick={onClick} aria-label={actionLabel ?? `${label} detayı`}
        className="basilir kart p-4 md:p-5 flex flex-col min-w-0 text-left hover:bg-yuzey-2 transition-colors">
        {body}
      </button>
    );
  }
  return <div className="kart p-4 md:p-5 flex flex-col min-w-0">{body}</div>;
}
