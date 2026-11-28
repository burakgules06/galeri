package com.galeri.app.model.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.UUID;

// Takas (V40): ayni kisiyle ayni gun arac verip arac almak. Para defterde ve araclarin odeme planlarinda; bu kayit
// hangi araclarin birlikte takaslandigini ve takas degerlerini tutar (trade_vehicle).
@Entity
@Table(name = "trade")
@Getter
@Setter
public class Trade extends BaseModel {

    @Id
    @GeneratedValue
    @Column(columnDefinition = "uuid")
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    // Karsi taraf: verdigimiz araclarin alicisi, aldigimiz araclarin saticisi
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contact_id", updatable = false)
    private Contact contact;

    @Column(name = "trade_date", nullable = false, updatable = false)
    private LocalDate tradeDate;

    // Takasi yapan calisan: verilen araclarda satan, gelenlerde alan
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "handled_by_id", updatable = false)
    private PanelUser handledBy;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by_id", updatable = false)
    private PanelUser createdBy;

    @Column(length = 500)
    private String description;
}
