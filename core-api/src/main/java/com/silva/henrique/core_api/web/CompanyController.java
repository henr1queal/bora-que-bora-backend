package com.silva.henrique.core_api.web;

import com.silva.henrique.core_api.security.CurrentUser;
import com.silva.henrique.core_api.service.CompanyService;
import com.silva.henrique.core_api.web.dto.CompanyInput;
import com.silva.henrique.core_api.web.dto.CompanyOutput;
import com.silva.henrique.core_api.web.dto.PaymentAccountInput;
import com.silva.henrique.core_api.web.dto.WalletVerificationOutput;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/companies")
public class CompanyController {

    private final CompanyService companyService;

    public CompanyController(CompanyService companyService) {
        this.companyService = companyService;
    }

    @PostMapping
    public ResponseEntity<CompanyOutput> create(@Validated(CompanyInput.OnCreate.class) @RequestBody CompanyInput input) {
        return ResponseEntity.status(HttpStatus.CREATED).body(companyService.create(CurrentUser.id(), input));
    }

    @GetMapping("/{id}")
    public ResponseEntity<CompanyOutput> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(companyService.getById(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<CompanyOutput> update(@PathVariable UUID id, @Valid @RequestBody CompanyInput input) {
        return ResponseEntity.ok(companyService.update(id, CurrentUser.id(), input));
    }

    @PostMapping("/{id}/payment-account")
    public ResponseEntity<CompanyOutput> linkPaymentAccount(@PathVariable UUID id,
                                                              @Valid @RequestBody PaymentAccountInput input) {
        return ResponseEntity.ok(companyService.linkPaymentAccount(id, CurrentUser.id(), input));
    }

    @PostMapping("/{id}/payment-account/test")
    public ResponseEntity<WalletVerificationOutput> requestWalletVerification(@PathVariable UUID id) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(companyService.requestWalletVerification(id, CurrentUser.id()));
    }

    @GetMapping("/{id}/payment-account/test")
    public ResponseEntity<WalletVerificationOutput> getLatestWalletVerification(@PathVariable UUID id) {
        WalletVerificationOutput output = companyService.getLatestWalletVerification(id, CurrentUser.id());
        return output == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(output);
    }
}
