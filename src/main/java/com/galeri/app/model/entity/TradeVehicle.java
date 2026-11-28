package com.galeri.app.model.entity;

import com.galeri.app.model.enums.TradeDirection;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

// Takastaki arac ve takas degeri (V40). OUT: verdigimiz arac (satis bedeli), IN: aldigimiz arac (alis bedeli).
@Entity
@Table(name = "trade_vehicle")
@Getter
@Setter
public class TradeVehicle extends BaseModel {

    @Id
    @GeneratedValue
    @Column(columnDefinition = "uuid")
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "trade_id", nullable = false, updatable = false)
    private UUID tradeId;

    @Column(name = "vehicle_id", nullable = false, updatable = false)
    private UUID vehicleId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 3, updatable = false)
    private TradeDirection direction;

    @Column(name = "value_cents", nullable = false, updatable = false)
    private Long valueCents;
}
