package com.galeri.app.exception.runtime;

import com.galeri.app.constant.ErrorMessageConstant;

// Takasa bagli kayit (takasla satilan / gelen arac, takas satiri) tek basina degistirilemez; takas butunuyle geri alinir.
public class TradeLockedException extends ApplicationRuntimeException {
    public TradeLockedException(String message) {
        super(message, ErrorMessageConstant.TRADE_LOCKED);
    }
}
