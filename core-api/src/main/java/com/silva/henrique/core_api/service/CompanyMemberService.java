package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.company.Company;
import com.silva.henrique.core_api.domain.company.CompanyRepository;
import com.silva.henrique.core_api.domain.companymember.CompanyMember;
import com.silva.henrique.core_api.domain.companymember.CompanyMemberRepository;
import com.silva.henrique.core_api.domain.companymember.CompanyMemberStatus;
import com.silva.henrique.core_api.domain.user.UserRepository;
import com.silva.henrique.core_api.web.dto.MyCompanyMembershipOutput;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

import static org.springframework.http.HttpStatus.NOT_FOUND;

/**
 * Suporte interno pro cadastro/vínculo de conta da equipe — quem decide QUAIS eventos cada pessoa
 * valida é o EventStaffService. Sem controller próprio: só EventStaffService e AuthService usam isso.
 */
@Service
public class CompanyMemberService {

    private final CompanyMemberRepository companyMemberRepository;
    private final CompanyRepository companyRepository;
    private final UserRepository userRepository;

    public CompanyMemberService(CompanyMemberRepository companyMemberRepository, CompanyRepository companyRepository,
                                 UserRepository userRepository) {
        this.companyMemberRepository = companyMemberRepository;
        this.companyRepository = companyRepository;
        this.userRepository = userRepository;
    }

    /** Busca o membro já cadastrado na empresa por e-mail, ou cria um novo (ACTIVE na hora se já tem conta). */
    @Transactional
    public CompanyMember findOrCreateForInvite(UUID companyId, String email) {
        String normalized = normalizeEmail(email);
        return companyMemberRepository.findByCompanyIdAndEmail(companyId, normalized)
                .orElseGet(() -> {
                    CompanyMember member = new CompanyMember(companyId, normalized);
                    userRepository.findByEmail(normalized).ifPresent(user -> member.activate(user.getId()));
                    companyMemberRepository.save(member);
                    return member;
                });
    }

    public CompanyMember findByIdOrThrow(UUID id) {
        return companyMemberRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Membro da equipe não encontrado."));
    }

    /** Chamado pelo AuthService logo depois de um novo usuário se cadastrar. */
    @Transactional
    public void activatePendingInvites(String email, UUID userId) {
        companyMemberRepository.findByEmailAndStatus(normalizeEmail(email), CompanyMemberStatus.PENDING)
                .forEach(member -> member.activate(userId));
    }

    /** De quais empresas o usuário logado faz parte da equipe (independente de ter empresa própria). */
    public List<MyCompanyMembershipOutput> listMyMemberships(UUID userId) {
        return companyMemberRepository.findByUserIdAndStatus(userId, CompanyMemberStatus.ACTIVE).stream()
                .map(member -> {
                    String companyName = companyRepository.findById(member.getCompanyId())
                            .map(Company::getName)
                            .orElse("Empresa");
                    return new MyCompanyMembershipOutput(member.getCompanyId(), companyName);
                })
                .toList();
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase();
    }
}
