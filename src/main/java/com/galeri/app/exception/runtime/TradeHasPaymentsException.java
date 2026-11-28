package com.galeri.app.exception.runtime;

import com.galeri.app.constant.ErrorMessageConstant;

// Takasin fark planindan sonradan tahsilat / odeme yapilmis: takas geri alinmadan once o odemeler geri alinmali.
public class TradeHasPaymentsException extends ApplicationRuntimeException {
    public TradeHasPaymentsException() {
        super("Takasın farkından tahsilat ya da ödeme yapılmış. Önce o ödemeleri geri alın.", ErrorMessageConstant.TRADE_HAS_PAYMENTS);
    }
}
