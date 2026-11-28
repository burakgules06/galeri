package com.galeri.app.exception.runtime;

import com.galeri.app.constant.ErrorMessageConstant;

// Takas bilgisi eksik ya da tutarsiz (verilen / alinan arac, fark plani, takas satiri); mesaj nedenini soyler.
public class InvalidTradeException extends ApplicationRuntimeException {
    public InvalidTradeException(String message) {
        super(message, ErrorMessageConstant.INVALID_TRADE);
    }
}
