package com.silva.henrique.core_api.domain.event;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface EventRepository extends JpaRepository<Event, UUID> {

    List<Event> findByCompanyId(UUID companyId);

    /** Só dispara encerramento automático pra quem configurou endsAt e ainda não encerrou. */
    List<Event> findByEndsAtBeforeAndEndedAtIsNull(Instant instant);

    /**
     * companyId/status/state/query são todos opcionais (null = sem filtro) — status é resolvido
     * pelo EventService (PUBLISHED pra catálogo público/visão de terceiro, null pra visão do dono).
     * :query já chega pronta como expressão de tsquery com prefixo (montada pelo EventService) —
     * por isso to_tsquery aqui, não websearch_to_tsquery (que não aceita sintaxe de prefixo ":*").
     */
    @Query(value = """
            SELECT * FROM events e
            WHERE e.deleted_at IS NULL
              AND (:companyId IS NULL OR e.company_id = :companyId)
              AND (:status IS NULL OR e.status = :status)
              AND (:state IS NULL OR e.state = :state)
              AND (:query IS NULL OR to_tsvector('portuguese', e.name) @@ to_tsquery('portuguese', :query))
            ORDER BY (e.ended_at IS NOT NULL) ASC, e.created_at DESC
            """,
            countQuery = """
            SELECT count(*) FROM events e
            WHERE e.deleted_at IS NULL
              AND (:companyId IS NULL OR e.company_id = :companyId)
              AND (:status IS NULL OR e.status = :status)
              AND (:state IS NULL OR e.state = :state)
              AND (:query IS NULL OR to_tsvector('portuguese', e.name) @@ to_tsquery('portuguese', :query))
            """,
            nativeQuery = true)
    Page<Event> search(@Param("companyId") UUID companyId, @Param("status") String status,
                        @Param("state") String state, @Param("query") String query, Pageable pageable);
}
