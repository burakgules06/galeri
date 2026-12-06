package com.galeri.app.controller;

import com.galeri.app.model.GenericResponse;
import com.galeri.app.model.request.CapitalRequests;
import com.galeri.app.model.response.CapitalResponses;
import com.galeri.app.model.response.LedgerEntryResponse;
import com.galeri.app.service.CapitalService;
import com.galeri.app.service.LedgerService;
import com.galeri.app.service.impl.GenericResponseService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

// Sermaye, donem kari ve kasa islemleri (Kasa altindaki ekranlar). Tamami para oldugu icin sadece ADMIN.
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class CapitalController {

    private final CapitalService capitalService;
    private final LedgerService ledgerService;
    private final GenericResponseService responseService;
    private final com.galeri.app.service.LoanService loanService;

    @GetMapping("/partners")
    @PreAuthorize("hasAnyRole('ADMIN', 'INVESTOR')")   // sermayedar: ortak secmek icin isimler; baskasinin parasi donmez
    public GenericResponse<List<CapitalResponses.Partner>> partners() {
        List<CapitalResponses.Partner> all = capitalService.partners();
        if (!com.galeri.app.security.CurrentUser.isInvestor()) return responseService.success(all);
        UUID me = com.galeri.app.security.CurrentUser.principal().userId();
        return responseService.success(all.stream().map(p -> me.equals(p.userId()) ? p
                : new CapitalResponses.Partner(p.userId(), p.name(), null, p.owner(), 0, 0, 0, 0)).toList());
    }

    @DeleteMapping("/partners/{userId}")
    public GenericResponse<Void> removePartner(@PathVariable UUID userId) {
        capitalService.removePartner(userId);
        return responseService.success(null);
    }

    @PutMapping("/partners/{userId}/base")
    public GenericResponse<CapitalResponses.Partner> setBase(@PathVariable UUID userId, @Valid @RequestBody CapitalRequests.Base request) {
        return responseService.success(capitalService.setBase(userId, request));
    }

    // Kisiler arasi borc (V33): sadece dukkan sahibi girer; sermayedar kendi taraf oldugu acik borclari gorur
    @GetMapping("/loans")
    @PreAuthorize("hasAnyRole('ADMIN', 'INVESTOR')")
    public GenericResponse<List<com.galeri.app.model.response.LoanBalance>> loans() {
        return responseService.success(loanService.balances());
    }

    @PostMapping("/loans")
    public GenericResponse<LedgerEntryResponse> lend(@Valid @RequestBody com.galeri.app.model.request.LoanRequest request) {
        return responseService.success(loanService.lend(request));
    }

    @PostMapping("/loans/repayments")
    public GenericResponse<LedgerEntryResponse> repay(@Valid @RequestBody com.galeri.app.model.request.LoanRequest request) {
        return responseService.success(loanService.repay(request));
    }

    @PostMapping("/capital-transfers")
    public GenericResponse<LedgerEntryResponse> transferCapital(@Valid @RequestBody CapitalRequests.CapitalTransfer request) {
        return responseService.success(loanService.transferCapital(request));   // nakdi yetmezse istege bagli borcla
    }

    @PostMapping("/partners/{userId}/capital")
    public GenericResponse<LedgerEntryResponse> move(@PathVariable UUID userId, @Valid @RequestBody CapitalRequests.Movement request) {
        return responseService.success(loanService.move(userId, request));   // cekiste nakdi yetmezse istege bagli borcla
    }

    @GetMapping("/reports/period-profit")
    public GenericResponse<CapitalResponses.PeriodProfit> periodProfit(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return responseService.success(capitalService.periodProfit(from, to));
    }

    // "Diger kazanclar" kartinin detayi: donemdeki hareketler tek tek
    @GetMapping("/reports/period-profit/other-incomes")
    public GenericResponse<java.util.List<LedgerEntryResponse>> otherIncomes(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return responseService.success(ledgerService.otherIncomeEntries(from, to));
    }

    @PostMapping("/profit-allocations")
    public GenericResponse<LedgerEntryResponse> allocate(@Valid @RequestBody CapitalRequests.Allocation request) {
        return responseService.success(capitalService.allocate(request));
    }

    @PostMapping("/transfers")
    @PreAuthorize("hasAnyRole('ADMIN', 'INVESTOR')")   // sermayedar: sadece kendi parasini, kendi payi kadar
    public GenericResponse<LedgerEntryResponse> transfer(@Valid @RequestBody CapitalRequests.Transfer request) {
        return responseService.success(ledgerService.transfer(request));
    }

    @PostMapping("/opening-balances")
    public GenericResponse<LedgerEntryResponse> openingBalance(@Valid @RequestBody CapitalRequests.Opening request) {
        return responseService.success(ledgerService.openingBalance(request));
    }
}
