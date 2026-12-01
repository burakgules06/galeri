package com.galeri.app.repository;

import com.galeri.app.model.entity.TradeVehicle;
import com.galeri.app.model.enums.TradeDirection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TradeVehicleRepository extends JpaRepository<TradeVehicle, UUID> {

    List<TradeVehicle> findByTradeIdOrderByCreatedAtAscIdAsc(UUID tradeId);

    List<TradeVehicle> findByTradeIdIn(Collection<UUID> tradeIds);

    Optional<TradeVehicle> findByVehicleIdAndDirection(UUID vehicleId, TradeDirection direction);

    boolean existsByVehicleIdAndDirection(UUID vehicleId, TradeDirection direction);
}
