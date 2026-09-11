package com.silva.henrique.core_api.web;

import com.silva.henrique.core_api.security.CurrentUser;
import com.silva.henrique.core_api.service.CompanyMemberService;
import com.silva.henrique.core_api.web.dto.MyCompanyMembershipOutput;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/company-memberships")
public class CompanyMembershipController {

    private final CompanyMemberService companyMemberService;

    public CompanyMembershipController(CompanyMemberService companyMemberService) {
        this.companyMemberService = companyMemberService;
    }

    @GetMapping("/me")
    public ResponseEntity<List<MyCompanyMembershipOutput>> mine() {
        return ResponseEntity.ok(companyMemberService.listMyMemberships(CurrentUser.id()));
    }
}
