package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.company.Company;
import com.silva.henrique.core_api.domain.company.CompanyRepository;
import com.silva.henrique.core_api.payment.asaas.AsaasClient;
import com.silva.henrique.core_api.payment.asaas.AsaasSubAccountRequest;
import com.silva.henrique.core_api.payment.asaas.AsaasSubAccountResponse;
import com.silva.henrique.core_api.web.dto.CompanyInput;
import com.silva.henrique.core_api.web.dto.CompanyOutput;
import com.silva.henrique.core_api.web.dto.PaymentAccountInput;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
public class CompanyService {

    private final CompanyRepository companyRepository;
    private final AsaasClient asaasClient;

    public CompanyService(CompanyRepository companyRepository, AsaasClient asaasClient) {
        this.companyRepository = companyRepository;
        this.asaasClient = asaasClient;
    }

    @Transactional
    public CompanyOutput create(UUID ownerUserId, CompanyInput input) {
        if (companyRepository.findByOwnerUserId(ownerUserId).isPresent()) {
            throw new ResponseStatusException(CONFLICT, "Usuário já possui uma empresa.");
        }
        Company company = new Company(ownerUserId, input.name(), input.document(), input.contactEmail(), input.contactPhone());
        companyRepository.save(company);
        return toOutput(company);
    }

    public CompanyOutput getById(UUID id) {
        return toOutput(findOrThrow(id));
    }

    @Transactional
    public CompanyOutput update(UUID id, UUID currentUserId, CompanyInput input) {
        Company company = findOrThrow(id);
        requireOwner(company, currentUserId);

        company.setName(input.name());
        company.setDocument(input.document());
        company.setContactEmail(input.contactEmail());
        company.setContactPhone(input.contactPhone());
        return toOutput(company);
    }

    @Transactional
    public CompanyOutput linkPaymentAccount(UUID id, UUID currentUserId, PaymentAccountInput input) {
        Company company = findOrThrow(id);
        requireOwner(company, currentUserId);

        if (company.getAsaasWalletId() != null) {
            throw new ResponseStatusException(CONFLICT, "Empresa já possui conta de pagamento vinculada.");
        }
        if (company.getDocument() == null || company.getContactEmail() == null) {
            throw new ResponseStatusException(BAD_REQUEST,
                    "Cadastre o documento (CPF/CNPJ) e o e-mail de contato da empresa antes de vincular pagamento.");
        }

        AsaasSubAccountRequest request = new AsaasSubAccountRequest(
                company.getName(), company.getContactEmail(), company.getDocument(), input.companyType(),
                input.mobilePhone(), input.incomeValue(), input.address(), input.addressNumber(), input.province(),
                input.postalCode());
        AsaasSubAccountResponse response = asaasClient.createSubAccount(request);

        company.linkAsaasAccount(response.id(), response.walletId());
        return toOutput(company);
    }

    public Company findOrThrow(UUID id) {
        return companyRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Empresa não encontrada."));
    }

    public void requireOwner(Company company, UUID currentUserId) {
        if (!company.isOwnedBy(currentUserId)) {
            throw new AccessDeniedException("Você não é o dono desta empresa.");
        }
    }

    private CompanyOutput toOutput(Company company) {
        return new CompanyOutput(company.getId(), company.getOwnerUserId(), company.getName(),
                company.getDocument(), company.getContactEmail(), company.getContactPhone(),
                company.getAsaasWalletId());
    }
}
