package com.galeri.app.service;

import com.galeri.app.model.request.TradeRequest;
import com.galeri.app.model.response.TradeResponse;

import java.util.List;
import java.util.UUID;

/**
 * Takas (V40, docs/MIMARI.md "Takas"): ayni kisiyle ayni gun stoktan arac verip arac almak, tek transaction'da.
 * Verilen araclar satilir, gelenler stoka girer; takasla kapanan kisim TRADE taksitiyle, fark bugunku odeme yontemleriyle.
 */
public interface TradeService {

    TradeResponse create(TradeRequest request);

    /** Galerinin takaslari, yeniden eskiye. */
    List<TradeResponse> list();

    TradeResponse get(UUID id);

    /**
     * Takasi butunuyle geri alir: verilen araclar stoka doner, gelenler kaldirilir. Gelen araclardan biri satilmissa (1073) ya da
     * farktan sonradan tahsilat / odeme yapilmissa (1074) geri alinmaz; takas gunu yapilan pesin fark odemesi kendiliginden geri alinir.
     */
    void undo(UUID id);
}
