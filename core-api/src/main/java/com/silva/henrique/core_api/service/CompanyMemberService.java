package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.company.Company;
import com.silva.henrique.core_api.domain.companymember.CompanyMember;
import com.silva.henrique.core_api.domain.companymember.CompanyMemberRepository;
import com.silva.henrique.core_api.domain.companymember.CompanyMemberStatus;
import com.silva.henrique.core_api.domain.user.UserRepository;
import com.silva.henrique.core_api.web.dto.CompanyMemberInput;
import com.silva.henrique.core_api.web.dto.CompanyMemberOutput;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

/** Equipe da produtora autorizada a validar ingresso — cada membro é um usuário com conta própria. */
@Service
public class CompanyMemberService {

    private final CompanyMemberRepository companyMemberRepository;
    private final CompanyService companyService;
    private final UserRepository userRepository;

    public CompanyMemberService(CompanyMemberRepository companyMemberRepository, CompanyService companyService,
                                 UserRepository userRepository) {
        this.companyMemberRepository = companyMemberRepository;
        this.companyService = companyService;
        this.userRepository = userRepository;
    }

    /**
     * Se o e-mail já tem conta, o membro entra ACTIVE na hora. Senão fica PENDING — quando alguém se
     * cadastrar com esse e-mail (ver AuthService.register), a ativação acontece sozinha.
     */
    @Transactional
    public CompanyMemberOutput invite(UUID companyId, UUID currentUserId, CompanyMemberInput input) {
        Company company = companyService.findOrThrow(companyId);
        companyService.requireOwner(company, currentUserId);

        String email = normalizeEmail(input.email());
        if (companyMemberRepository.findByCompanyIdAndEmail(companyId, email).isPresent()) {
            throw new ResponseStatusException(CONFLICT, "Esse e-mail já foi convidado pra essa empresa.");
        }

        CompanyMember member = new CompanyMember(companyId, email);
        userRepository.findByEmail(email).ifPresent(user -> member.activate(user.getId()));
        companyMemberRepository.save(member);
        return toOutput(member);
    }

    public List<CompanyMemberOutput> list(UUID companyId, UUID currentUserId) {
        Company company = companyService.findOrThrow(companyId);
        companyService.requireOwner(company, currentUserId);
        return companyMemberRepository.findByCompanyIdOrderByCreatedAtAsc(companyId).stream()
                .map(this::toOutput)
                .toList();
    }

    @Transactional
    public void remove(UUID companyId, UUID memberId, UUID currentUserId) {
        Company company = companyService.findOrThrow(companyId);
        companyService.requireOwner(company, currentUserId);

        CompanyMember member = companyMemberRepository.findById(memberId)
                .filter(m -> m.getCompanyId().equals(companyId))
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Membro não encontrado."));
        companyMemberRepository.delete(member);
    }

    /** Chamado pelo AuthService logo depois de um novo usuário se cadastrar. */
    @Transactional
    public void activatePendingInvites(String email, UUID userId) {
        companyMemberRepository.findByEmailAndStatus(normalizeEmail(email), CompanyMemberStatus.PENDING)
                .forEach(member -> member.activate(userId));
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase();
    }

    private CompanyMemberOutput toOutput(CompanyMember member) {
        return new CompanyMemberOutput(member.getId(), member.getCompanyId(), member.getEmail(),
                member.getRole(), member.getStatus());
    }
}
