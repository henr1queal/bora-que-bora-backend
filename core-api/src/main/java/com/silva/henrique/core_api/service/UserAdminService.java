package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.user.User;
import com.silva.henrique.core_api.domain.user.UserRepository;
import com.silva.henrique.core_api.domain.user.UserRole;
import com.silva.henrique.core_api.security.CurrentUser;
import com.silva.henrique.core_api.web.dto.UserAdminOutput;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

/** Ações de moderação de conta — tudo aqui é restrito a ROOT. */
@Service
public class UserAdminService {

    private final UserRepository userRepository;

    public UserAdminService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public Page<UserAdminOutput> list(String query, Pageable pageable) {
        CurrentUser.requireRoot();
        String q = query == null ? "" : query.trim();
        return userRepository.findByEmailContainingIgnoreCaseOrNameContainingIgnoreCase(q, q, pageable)
                .map(this::toOutput);
    }

    @Transactional
    public void ban(UUID userId) {
        CurrentUser.requireRoot();
        User user = findOrThrow(userId);
        if (user.getRole() == UserRole.ROOT) {
            throw new ResponseStatusException(CONFLICT, "Não é possível banir outra conta ROOT.");
        }
        user.ban();
    }

    @Transactional
    public void unban(UUID userId) {
        CurrentUser.requireRoot();
        User user = findOrThrow(userId);
        user.unban();
    }

    private User findOrThrow(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Usuário não encontrado."));
    }

    private UserAdminOutput toOutput(User user) {
        return new UserAdminOutput(user.getId(), user.getName(), user.getEmail(), user.getRole(), user.getStatus(),
                user.getCreatedAt());
    }
}
