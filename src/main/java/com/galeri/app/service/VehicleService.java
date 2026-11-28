package com.galeri.app.service;

import com.galeri.app.model.enums.VehicleStatus;
import com.galeri.app.model.request.VehiclePartsRequest;
import com.galeri.app.model.request.VehicleRequest;
import com.galeri.app.model.request.BasketSaleRequest;
import com.galeri.app.model.request.VehicleSaleRequest;
import com.galeri.app.model.response.VehicleDetailAdmin;
import com.galeri.app.model.response.VehicleSummary;

import java.util.List;
import java.util.UUID;

public interface VehicleService {
    List<VehicleSummary> search(String q, VehicleStatus status);

    /** ADMIN'e VehicleDetailAdmin, STAFF'a VehicleDetail (para alanlari olmadan) doner. */
    Object detail(UUID id);

    /** Yonetici her araca; sermayedar sadece sahibi oldugu (tek ya da ortak, konsinye) araca erisir; degilse 403. */
    void requireAccess(UUID vehicleId);

    VehicleDetailAdmin create(VehicleRequest request);

    VehicleDetailAdmin update(UUID id, VehicleRequest request);

    /** Aracin donanim listesini bastan yazar; temizlenmis listeyi doner (yonetici ve arac giren calisan). */
    java.util.List<String> updateEquipment(java.util.UUID id, com.galeri.app.model.request.VehicleEquipmentRequest request);

    VehicleDetailAdmin updateParts(UUID id, VehiclePartsRequest request);

    /** Satis + odeme plani; satis deftere odeyen basina yazilir (bkz. PaymentPlanService.recordSale). */
    VehicleDetailAdmin sell(UUID id, VehicleSaleRequest request);

    /** Satisi geri alir: hic taksit odenmemis olmali; arac stoka doner. */
    VehicleDetailAdmin undoSale(UUID id);

    /** Yanlis girilen stoktaki araci kaldirir: hareketleri terslenir, alis plani silinir, arac REMOVED olur (1054). */
    void remove(UUID id);

    /** Toplu satis: ayni aliciya birden fazla arac, tek odeme plani. Ilk aracin detayini dondurur. */
    VehicleDetailAdmin sellBasket(BasketSaleRequest request);

    // ---- takas (V40): sadece TradeService cagirir; takas satiri serbest, takas kilidi yok

    /** Takasla gelen araci acar; planinda takas satiri (TRADE) olabilir. */
    VehicleDetailAdmin createForTrade(VehicleRequest request);

    /** Takasla satilan aracin satisini geri alir (takas geri alinirken). */
    void undoSaleForTrade(UUID id);

    /** Takasla gelen araci kaldirir (takas geri alinirken). */
    void removeForTrade(UUID id);
}
