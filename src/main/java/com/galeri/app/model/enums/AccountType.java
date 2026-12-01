package com.galeri.app.model.enums;

// Degerler account_type_check kisitiyla (son tanim V12) birebir ayni olmali (bkz. docs/MIMARI.md §3).
// BALANCE: kisinin carisi, CAPITAL: ortagin sermayesi, VEHICLE: aracin maliyeti, OPENING: acilis bakiyelerinin karsi hesabi,
// PORTFOLIO (V12): ciroda cek / senedin gectigi ara hesap (bakiyesi hep 0).
// TRADE (V40): takasta verilen ve alinan araclarin karsilastigi ara hesap (bakiyesi hep 0).
public enum AccountType {
    CASH, BANK, BALANCE, CAPITAL, VEHICLE, EXPENSE, INCOME, OPENING, PORTFOLIO, TRADE;

    /** Gercek para tutan hesaplar: masraf bunlardan odenir, bakiyesi ekranda gosterilir. */
    public boolean isMoneyAccount() {
        return this == CASH || this == BANK;
    }
}
