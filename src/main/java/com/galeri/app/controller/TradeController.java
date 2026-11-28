package com.galeri.app.controller;

import com.galeri.app.model.request.TradeRequest;
import com.galeri.app.model.GenericResponse;
import com.galeri.app.model.response.TradeResponse;
import com.galeri.app.service.TradeService;
import com.galeri.app.service.impl.GenericResponseService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

// Takas (V40): para ve odeme plani icerdigi icin sadece yonetici.
@RestController
@RequestMapping("/api/trades")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class TradeController {

    private final TradeService tradeService;
    private final GenericResponseService responseService;

    @GetMapping
    public GenericResponse<List<TradeResponse>> list() {
        return responseService.success(tradeService.list());
    }

    @GetMapping("/{id}")
    public GenericResponse<TradeResponse> get(@PathVariable UUID id) {
        return responseService.success(tradeService.get(id));
    }

    @PostMapping
    public GenericResponse<TradeResponse> create(@Valid @RequestBody TradeRequest request) {
        return responseService.success(tradeService.create(request));
    }

    // Takasi butunuyle geri al: verilenler stoka doner, gelenler kaldirilir
    @DeleteMapping("/{id}")
    public GenericResponse<Void> undo(@PathVariable UUID id) {
        tradeService.undo(id);
        return responseService.success(null);
    }
}
