package com.silva.henrique.core_api.web;

import com.silva.henrique.core_api.security.CurrentUser;
import com.silva.henrique.core_api.service.CompanyMemberService;
import com.silva.henrique.core_api.web.dto.CompanyMemberInput;
import com.silva.henrique.core_api.web.dto.CompanyMemberOutput;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/companies/{companyId}/members")
public class CompanyMemberController {

    private final CompanyMemberService companyMemberService;

    public CompanyMemberController(CompanyMemberService companyMemberService) {
        this.companyMemberService = companyMemberService;
    }

    @PostMapping
    public ResponseEntity<CompanyMemberOutput> invite(@PathVariable UUID companyId,
                                                        @Valid @RequestBody CompanyMemberInput input) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(companyMemberService.invite(companyId, CurrentUser.id(), input));
    }

    @GetMapping
    public ResponseEntity<List<CompanyMemberOutput>> list(@PathVariable UUID companyId) {
        return ResponseEntity.ok(companyMemberService.list(companyId, CurrentUser.id()));
    }

    @DeleteMapping("/{memberId}")
    public ResponseEntity<Void> remove(@PathVariable UUID companyId, @PathVariable UUID memberId) {
        companyMemberService.remove(companyId, memberId, CurrentUser.id());
        return ResponseEntity.noContent().build();
    }
}
