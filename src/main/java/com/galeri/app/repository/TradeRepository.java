package com.galeri.app.repository;

import com.galeri.app.model.entity.Trade;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TradeRepository extends JpaRepository<Trade, UUID> {

    List<Trade> findByTenantIdOrderByTradeDateDescCreatedAtDesc(UUID tenantId);
}
