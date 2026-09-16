package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.batch.BatchRepository;
import com.silva.henrique.core_api.domain.company.CompanyRepository;
import com.silva.henrique.core_api.domain.event.AgeRating;
import com.silva.henrique.core_api.domain.event.BrazilianState;
import com.silva.henrique.core_api.domain.event.Event;
import com.silva.henrique.core_api.domain.event.EventRepository;
import com.silva.henrique.core_api.domain.event.EventStatus;
import com.silva.henrique.core_api.domain.tickettype.TicketTypeRepository;
import com.silva.henrique.core_api.domain.user.UserRole;
import com.silva.henrique.core_api.security.AuthenticatedPrincipal;
import com.silva.henrique.core_api.web.dto.EventInput;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventServiceTest {

    @Mock
    private EventRepository eventRepository;
    @Mock
    private CompanyRepository companyRepository;
    @Mock
    private HtmlSanitizerService htmlSanitizerService;
    @Mock
    private EventCancellationProducer eventCancellationProducer;
    @Mock
    private com.silva.henrique.core_api.image.ImageProcessingService imageProcessingService;
    @Mock
    private com.silva.henrique.core_api.storage.ObjectStorageClient objectStorageClient;
    @Mock
    private TicketTypeRepository ticketTypeRepository;
    @Mock
    private BatchRepository batchRepository;
    @Mock
    private TicketService ticketService;
    @Mock
    private com.silva.henrique.core_api.email.EmailService emailService;

    private EventService eventService;

    @BeforeEach
    void setUp() {
        eventService = new EventService(eventRepository, companyRepository, htmlSanitizerService,
                eventCancellationProducer, imageProcessingService, objectStorageClient, ticketTypeRepository,
                batchRepository, ticketService, emailService);
        lenient().when(htmlSanitizerService.sanitize(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private EventInput inputWithStartsAt(Instant startsAt) {
        return new EventInput("Show Teste", "<p>x</p>", BrazilianState.AL, "Maceió", "Rua X", startsAt,
                AgeRating.SIXTEEN, 48, true, null, null);
    }

    private Event eventOf(UUID companyId, Instant startsAt) {
        Event event = new Event(companyId, "Show Teste", "<p>x</p>", BrazilianState.AL, "Maceió", "Rua X", startsAt);
        ReflectionTestUtils.setField(event, "id", UUID.randomUUID());
        return event;
    }

    private void loginAs(UserRole role) {
        var principal = new AuthenticatedPrincipal(UUID.randomUUID(), null, role);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void create_comDataFutura_criaComSucesso() {
        UUID companyId = UUID.randomUUID();
        Instant future = Instant.now().plus(30, ChronoUnit.DAYS);

        eventService.create(companyId, inputWithStartsAt(future));

        verify(eventRepository).save(any(Event.class));
    }

    @Test
    void create_comDataPassada_rejeitaCom400() {
        UUID companyId = UUID.randomUUID();
        Instant past = Instant.now().minus(1, ChronoUnit.DAYS);

        assertThatThrownBy(() -> eventService.create(companyId, inputWithStartsAt(past)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("futuro");
    }

    @Test
    void create_endsAtAntesDeStartsAt_rejeitaCom400() {
        UUID companyId = UUID.randomUUID();
        Instant startsAt = Instant.now().plus(30, ChronoUnit.DAYS);
        EventInput input = new EventInput("Show Teste", "<p>x</p>", BrazilianState.AL, "Maceió", "Rua X", startsAt,
                AgeRating.SIXTEEN, 48, true, null, startsAt.minus(1, ChronoUnit.HOURS));

        assertThatThrownBy(() -> eventService.create(companyId, input))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("depois do início");
    }

    @Test
    void update_eventoDraftComDataPassada_rejeitaCom400() {
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId, Instant.now().plus(30, ChronoUnit.DAYS));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        Instant past = Instant.now().minus(1, ChronoUnit.DAYS);
        assertThatThrownBy(() -> eventService.update(event.getId(), companyId, inputWithStartsAt(past)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("futuro");
    }

    @Test
    void update_eventoPublicadoComMesmaDataJaPassada_naoQuebra() {
        UUID companyId = UUID.randomUUID();
        Instant pastStartsAt = Instant.now().minus(1, ChronoUnit.DAYS);
        Event event = eventOf(companyId, pastStartsAt);
        event.approve();
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        eventService.update(event.getId(), companyId, inputWithStartsAt(pastStartsAt));

        assertThat(event.getStartsAt()).isEqualTo(pastStartsAt);
    }

    @Test
    void publish_eventoValido_vaiParaRevisaoEmVezDePublicarDireto() {
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId, Instant.now().plus(30, ChronoUnit.DAYS));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));
        var company = new com.silva.henrique.core_api.domain.company.Company(
                UUID.randomUUID(), "Produtora", null, "a@a.com", "1");
        company.linkAsaasWallet("wallet-123");
        company.markWalletVerified();
        when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));
        var ticketType = new com.silva.henrique.core_api.domain.tickettype.TicketType(event.getId(), "Pista", 0);
        ReflectionTestUtils.setField(ticketType, "id", UUID.randomUUID());
        when(ticketTypeRepository.findByEventIdOrderByDisplayOrderAsc(event.getId())).thenReturn(List.of(ticketType));
        when(batchRepository.existsByTicketTypeId(ticketType.getId())).thenReturn(true);

        eventService.publish(event.getId(), companyId);

        assertThat(event.getStatus()).isEqualTo(EventStatus.PENDING_REVIEW);
    }

    @Test
    void approve_comoRoot_publicaEventoEAvisaProdutoraPorEmail() {
        loginAs(UserRole.ROOT);
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId, Instant.now().plus(30, ChronoUnit.DAYS));
        event.submitForReview();
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));
        var company = new com.silva.henrique.core_api.domain.company.Company(
                UUID.randomUUID(), "Produtora", null, "produtora@teste.com", "1");
        when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));

        eventService.approve(event.getId());

        assertThat(event.getStatus()).isEqualTo(EventStatus.PUBLISHED);
        verify(emailService).sendEventApproved("produtora@teste.com", event.getName());
    }

    @Test
    void approve_semSerRoot_negaAcesso() {
        loginAs(UserRole.USER);
        UUID eventId = UUID.randomUUID();

        assertThatThrownBy(() -> eventService.approve(eventId)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void approve_eventoNaoEstaPendente_rejeitaComConflito() {
        loginAs(UserRole.ROOT);
        Event event = eventOf(UUID.randomUUID(), Instant.now().plus(30, ChronoUnit.DAYS));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventService.approve(event.getId()))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("aguardando revisão");
    }

    @Test
    void reject_comoRoot_voltaParaDraftComMotivo() {
        loginAs(UserRole.ROOT);
        Event event = eventOf(UUID.randomUUID(), Instant.now().plus(30, ChronoUnit.DAYS));
        event.submitForReview();
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        eventService.reject(event.getId(), "Nome de evento já usado por outra produtora.");

        assertThat(event.getStatus()).isEqualTo(EventStatus.DRAFT);
        assertThat(event.getRejectionReason()).isEqualTo("Nome de evento já usado por outra produtora.");
    }

    @Test
    void reject_semSerRoot_negaAcesso() {
        loginAs(UserRole.USER);
        UUID eventId = UUID.randomUUID();

        assertThatThrownBy(() -> eventService.reject(eventId, "motivo"))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void listPendingReview_semSerRoot_negaAcesso() {
        loginAs(UserRole.USER);
        Pageable pageable = Pageable.ofSize(20);

        assertThatThrownBy(() -> eventService.listPendingReview(pageable)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void openGates_comoDono_abrePortao() {
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId, Instant.now().plus(30, ChronoUnit.DAYS));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        eventService.openGates(event.getId(), companyId);

        assertThat(event.isGatesOpen()).isTrue();
    }

    @Test
    void openGates_comoRootSemSerDono_tambemFunciona() {
        loginAs(UserRole.ROOT);
        Event event = eventOf(UUID.randomUUID(), Instant.now().plus(30, ChronoUnit.DAYS));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        eventService.openGates(event.getId(), UUID.randomUUID());

        assertThat(event.isGatesOpen()).isTrue();
    }

    @Test
    void openGates_terceiroSemSerDonoNemRoot_negaAcesso() {
        loginAs(UserRole.USER);
        Event event = eventOf(UUID.randomUUID(), Instant.now().plus(30, ChronoUnit.DAYS));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventService.openGates(event.getId(), UUID.randomUUID()))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(event.isGatesOpen()).isFalse();
    }

    @Test
    void closeGates_comoDono_fechaPortao() {
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId, Instant.now().plus(30, ChronoUnit.DAYS));
        event.openGates();
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        eventService.closeGates(event.getId(), companyId);

        assertThat(event.isGatesOpen()).isFalse();
    }

    @Test
    void openGates_eventoEncerrado_rejeitaComConflito() {
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId, Instant.now().plus(30, ChronoUnit.DAYS));
        event.end();
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventService.openGates(event.getId(), companyId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("encerrado");
        assertThat(event.isGatesOpen()).isFalse();
    }

    @Test
    void end_comoDono_encerraEFechaPortao() {
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId, Instant.now().plus(30, ChronoUnit.DAYS));
        event.openGates();
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        eventService.end(event.getId(), companyId);

        assertThat(event.getEndedAt()).isNotNull();
        assertThat(event.isGatesOpen()).isFalse();
    }

    @Test
    void end_jaEncerrado_naoQuebraEMantemEndedAtOriginal() {
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId, Instant.now().plus(30, ChronoUnit.DAYS));
        event.end();
        Instant firstEndedAt = event.getEndedAt();
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        eventService.end(event.getId(), companyId);

        assertThat(event.getEndedAt()).isEqualTo(firstEndedAt);
    }

    @Test
    void end_terceiroSemSerDonoNemRoot_negaAcesso() {
        loginAs(UserRole.USER);
        Event event = eventOf(UUID.randomUUID(), Instant.now().plus(30, ChronoUnit.DAYS));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventService.end(event.getId(), UUID.randomUUID()))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(event.getEndedAt()).isNull();
    }

    @Test
    void endAutomatically_semDonoNemContextoDeUsuario_encerraMesmoAssim() {
        Event event = eventOf(UUID.randomUUID(), Instant.now().plus(30, ChronoUnit.DAYS));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        eventService.endAutomatically(event.getId());

        assertThat(event.getEndedAt()).isNotNull();
    }

    @Test
    void endAutomatically_eventoInexistente_naoQuebra() {
        UUID eventId = UUID.randomUUID();
        when(eventRepository.findById(eventId)).thenReturn(Optional.empty());

        eventService.endAutomatically(eventId);
    }

    @Test
    void findEndableEvents_delegaPraORepositorio() {
        Instant now = Instant.now();
        when(eventRepository.findByEndsAtBeforeAndEndedAtIsNull(now)).thenReturn(List.of());

        eventService.findEndableEvents(now);

        verify(eventRepository).findByEndsAtBeforeAndEndedAtIsNull(now);
    }

    @Test
    void update_comoRootSemSerDono_tambemFunciona() {
        loginAs(UserRole.ROOT);
        Instant startsAt = Instant.now().plus(30, ChronoUnit.DAYS);
        Event event = eventOf(UUID.randomUUID(), startsAt);
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        eventService.update(event.getId(), UUID.randomUUID(), inputWithStartsAt(startsAt));

        assertThat(event.getName()).isEqualTo("Show Teste");
    }

    @Test
    void update_terceiroSemSerDonoNemRoot_negaAcesso() {
        loginAs(UserRole.USER);
        Instant startsAt = Instant.now().plus(30, ChronoUnit.DAYS);
        Event event = eventOf(UUID.randomUUID(), startsAt);
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventService.update(event.getId(), UUID.randomUUID(), inputWithStartsAt(startsAt)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void cancel_comoRootSemSerDono_tambemFunciona() {
        loginAs(UserRole.ROOT);
        Event event = eventOf(UUID.randomUUID(), Instant.now().plus(30, ChronoUnit.DAYS));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        eventService.cancel(event.getId(), UUID.randomUUID());

        assertThat(event.getStatus()).isEqualTo(EventStatus.CANCELLED);
    }

    @Test
    void cancel_terceiroSemSerDonoNemRoot_negaAcesso() {
        loginAs(UserRole.USER);
        Event event = eventOf(UUID.randomUUID(), Instant.now().plus(30, ChronoUnit.DAYS));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventService.cancel(event.getId(), UUID.randomUUID()))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void cancel_eventoJaCancelado_rejeitaComConflito() {
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId, Instant.now().plus(30, ChronoUnit.DAYS));
        event.cancel();
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventService.cancel(event.getId(), companyId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("já está cancelado");
    }

    @Test
    void cancel_eventoJaEncerrado_rejeitaComConflito() {
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId, Instant.now().plus(30, ChronoUnit.DAYS));
        event.end();
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventService.cancel(event.getId(), companyId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("já encerrado");
    }

    @Test
    void cancel_eventoJaComecou_rejeitaComConflito() {
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId, Instant.now().minus(1, ChronoUnit.HOURS));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventService.cancel(event.getId(), companyId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("já começou");
        assertThat(event.getStatus()).isNotEqualTo(EventStatus.CANCELLED);
    }

    @Test
    void cancel_comIngressoJaValidadoNaPortaria_rejeitaComConflito() {
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId, Instant.now().plus(30, ChronoUnit.DAYS));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));
        when(ticketService.hasUsedTicketForEvent(event.getId())).thenReturn(true);

        assertThatThrownBy(() -> eventService.cancel(event.getId(), companyId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("já existem ingressos validados");
        assertThat(event.getStatus()).isNotEqualTo(EventStatus.CANCELLED);
    }

    @Test
    void uploadImage_comoRootSemSerDono_tambemFunciona() throws Exception {
        loginAs(UserRole.ROOT);
        Event event = eventOf(UUID.randomUUID(), Instant.now().plus(30, ChronoUnit.DAYS));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));
        org.springframework.web.multipart.MultipartFile file = org.mockito.Mockito.mock(org.springframework.web.multipart.MultipartFile.class);
        when(file.getBytes()).thenReturn(new byte[]{1, 2, 3});
        when(imageProcessingService.process(any()))
                .thenReturn(new com.silva.henrique.core_api.image.ImageProcessingService.ProcessedImage(new byte[]{1}, new byte[]{2}));
        when(objectStorageClient.uploadPublic(any(), any(), any())).thenReturn("https://cdn/x.webp");

        eventService.uploadImage(event.getId(), UUID.randomUUID(), file);

        assertThat(event.getImageUrl()).isEqualTo("https://cdn/x.webp");
    }

    @Test
    void uploadImage_terceiroSemSerDonoNemRoot_negaAcesso() {
        loginAs(UserRole.USER);
        Event event = eventOf(UUID.randomUUID(), Instant.now().plus(30, ChronoUnit.DAYS));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));
        org.springframework.web.multipart.MultipartFile file = org.mockito.Mockito.mock(org.springframework.web.multipart.MultipartFile.class);

        assertThatThrownBy(() -> eventService.uploadImage(event.getId(), UUID.randomUUID(), file))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void getById_eventoNaoPublicadoComoRootSemSerDono_tambemFunciona() {
        loginAs(UserRole.ROOT);
        Event event = eventOf(UUID.randomUUID(), Instant.now().plus(30, ChronoUnit.DAYS));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        assertThat(eventService.getById(event.getId(), UUID.randomUUID())).isNotNull();
    }

    @Test
    void getById_eventoNaoPublicadoTerceiroSemSerDonoNemRoot_negaAcesso() {
        loginAs(UserRole.USER);
        Event event = eventOf(UUID.randomUUID(), Instant.now().plus(30, ChronoUnit.DAYS));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventService.getById(event.getId(), UUID.randomUUID()))
                .isInstanceOf(AccessDeniedException.class);
    }

    /**
     * Regressão: GET /events/{id} é permitAll — visitante anônimo (sem SecurityContext, exatamente
     * como o AnonymousAuthenticationFilter do Spring Security deixa em produção) tentando ver um
     * evento não publicado tinha que cair em "não é dono" (403), mas CurrentUser.isRoot() fazia um
     * cast direto pro principal autenticado e virava ClassCastException/NPE não tratada (500) — foi
     * exatamente o "erro ao ver o evento" relatado em produção.
     */
    @Test
    void getById_eventoNaoPublicadoVisitanteAnonimo_negaAcessoSemQuebrar() {
        Event event = eventOf(UUID.randomUUID(), Instant.now().plus(30, ChronoUnit.DAYS));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventService.getById(event.getId(), null))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void publish_comoRootSemSerDono_tambemFunciona() {
        loginAs(UserRole.ROOT);
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId, Instant.now().plus(30, ChronoUnit.DAYS));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));
        var company = new com.silva.henrique.core_api.domain.company.Company(
                UUID.randomUUID(), "Produtora", null, "a@a.com", "1");
        company.linkAsaasWallet("wallet-123");
        company.markWalletVerified();
        when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));
        var ticketType = new com.silva.henrique.core_api.domain.tickettype.TicketType(event.getId(), "Pista", 0);
        ReflectionTestUtils.setField(ticketType, "id", UUID.randomUUID());
        when(ticketTypeRepository.findByEventIdOrderByDisplayOrderAsc(event.getId())).thenReturn(List.of(ticketType));
        when(batchRepository.existsByTicketTypeId(ticketType.getId())).thenReturn(true);

        eventService.publish(event.getId(), UUID.randomUUID());

        assertThat(event.getStatus()).isEqualTo(EventStatus.PENDING_REVIEW);
    }

    @Test
    void publish_terceiroSemSerDonoNemRoot_negaAcesso() {
        loginAs(UserRole.USER);
        Event event = eventOf(UUID.randomUUID(), Instant.now().plus(30, ChronoUnit.DAYS));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventService.publish(event.getId(), UUID.randomUUID()))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void listPendingReview_comoRoot_filtraPorPendingReview() {
        loginAs(UserRole.ROOT);
        Pageable pageable = Pageable.ofSize(20);
        when(eventRepository.search(isNull(), eq("PENDING_REVIEW"), isNull(), isNull(), eq(pageable)))
                .thenReturn(Page.empty());

        eventService.listPendingReview(pageable);

        verify(eventRepository).search(isNull(), eq("PENDING_REVIEW"), isNull(), isNull(), eq(pageable));
    }

    @Test
    void searchAsAdmin_semSerRoot_negaAcesso() {
        loginAs(UserRole.USER);

        assertThatThrownBy(() -> eventService.searchAsAdmin(EventStatus.PUBLISHED, null, Pageable.ofSize(20)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void searchAsAdmin_comoRoot_filtraPorStatusEQuery() {
        loginAs(UserRole.ROOT);
        Pageable pageable = Pageable.ofSize(20);
        when(eventRepository.search(isNull(), eq("PUBLISHED"), isNull(), eq("forro:*"), eq(pageable)))
                .thenReturn(Page.empty());

        eventService.searchAsAdmin(EventStatus.PUBLISHED, "forro", pageable);

        verify(eventRepository).search(isNull(), eq("PUBLISHED"), isNull(), eq("forro:*"), eq(pageable));
    }
}
