package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.event.BrazilianState;
import com.silva.henrique.core_api.domain.event.Event;
import com.silva.henrique.core_api.domain.event.EventRepository;
import com.silva.henrique.core_api.domain.ticket.Ticket;
import com.silva.henrique.core_api.domain.ticket.TicketRepository;
import com.silva.henrique.core_api.domain.ticket.TicketStatus;
import com.silva.henrique.core_api.domain.ticket.TicketTransfer;
import com.silva.henrique.core_api.domain.ticket.TicketTransferRepository;
import com.silva.henrique.core_api.domain.ticket.TicketTransferStatus;
import com.silva.henrique.core_api.domain.tickettype.TicketTypeRepository;
import com.silva.henrique.core_api.domain.user.User;
import com.silva.henrique.core_api.domain.user.UserRepository;
import com.silva.henrique.core_api.email.EmailService;
import com.silva.henrique.core_api.web.dto.TicketTransferDetailsOutput;
import com.silva.henrique.core_api.web.dto.TicketTransferOutput;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TicketTransferServiceTest {

    @Mock
    private TicketRepository ticketRepository;
    @Mock
    private TicketTransferRepository ticketTransferRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private EventRepository eventRepository;
    @Mock
    private TicketTypeRepository ticketTypeRepository;
    @Mock
    private EmailService emailService;

    private TicketTransferService service;

    private void setUp() {
        service = new TicketTransferService(ticketRepository, ticketTransferRepository, userRepository,
                eventRepository, ticketTypeRepository, emailService, "http://localhost:3000");
    }

    private Event eventOf(UUID id) {
        Event event = new Event(UUID.randomUUID(), "Show Teste", "<p>x</p>", BrazilianState.AL, "Maceió", "Rua X",
                Instant.now().plus(30, ChronoUnit.DAYS));
        ReflectionTestUtils.setField(event, "id", id);
        return event;
    }

    private Ticket ticketOf(UUID eventId, UUID buyerUserId) {
        Ticket ticket = new Ticket(UUID.randomUUID(), eventId, UUID.randomUUID(), UUID.randomUUID(), buyerUserId,
                1, "code123", "11144477735", "Titular Antigo");
        ReflectionTestUtils.setField(ticket, "id", UUID.randomUUID());
        return ticket;
    }

    @Test
    void initiate_titularAtual_criaConviteEEnviaEmail() {
        setUp();
        UUID buyerUserId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        Event event = eventOf(eventId);
        Ticket ticket = ticketOf(eventId, buyerUserId);

        when(ticketRepository.findById(ticket.getId())).thenReturn(Optional.of(ticket));
        when(eventRepository.findById(eventId)).thenReturn(Optional.of(event));
        when(ticketTransferRepository.existsByOriginalTicketIdAndStatus(ticket.getId(), TicketTransferStatus.PENDING))
                .thenReturn(false);
        when(userRepository.existsByEmail("novo@teste.com")).thenReturn(false);

        TicketTransferOutput output = service.initiate(ticket.getId(), buyerUserId, "novo@teste.com");

        assertThat(output.recipientEmail()).isEqualTo("novo@teste.com");
        assertThat(output.status()).isEqualTo(TicketTransferStatus.PENDING);
        verify(ticketTransferRepository).saveAndFlush(any(TicketTransfer.class));
        verify(emailService).sendTicketTransferInvite(eq("novo@teste.com"), eq("Show Teste"), any(), eq(false));
    }

    @Test
    void initiate_naoETitularAtual_negaAcesso() {
        setUp();
        UUID eventId = UUID.randomUUID();
        Ticket ticket = ticketOf(eventId, UUID.randomUUID());
        when(ticketRepository.findById(ticket.getId())).thenReturn(Optional.of(ticket));

        assertThatThrownBy(() -> service.initiate(ticket.getId(), UUID.randomUUID(), "novo@teste.com"))
                .isInstanceOf(AccessDeniedException.class);
        verify(ticketTransferRepository, never()).save(any());
    }

    @Test
    void initiate_titularAtualEQuemRecebeuUmaTransferenciaAnterior_podeIniciarNova() {
        setUp();
        UUID eventId = UUID.randomUUID();
        UUID currentHolderId = UUID.randomUUID();
        Event event = eventOf(eventId);
        Ticket clone = ticketOf(eventId, UUID.randomUUID());
        ReflectionTestUtils.setField(clone, "holderUserId", currentHolderId);

        when(ticketRepository.findById(clone.getId())).thenReturn(Optional.of(clone));
        when(eventRepository.findById(eventId)).thenReturn(Optional.of(event));
        when(ticketTransferRepository.existsByOriginalTicketIdAndStatus(clone.getId(), TicketTransferStatus.PENDING))
                .thenReturn(false);
        lenient().when(userRepository.existsByEmail(any())).thenReturn(false);

        TicketTransferOutput output = service.initiate(clone.getId(), currentHolderId, "outra@teste.com");

        assertThat(output).isNotNull();
    }

    @Test
    void initiate_ingressoJaUsado_rejeitaComConflito() {
        setUp();
        UUID buyerUserId = UUID.randomUUID();
        Ticket ticket = ticketOf(UUID.randomUUID(), buyerUserId);
        ticket.setStatus(TicketStatus.USED);
        when(ticketRepository.findById(ticket.getId())).thenReturn(Optional.of(ticket));

        assertThatThrownBy(() -> service.initiate(ticket.getId(), buyerUserId, "novo@teste.com"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("check-in");
    }

    @Test
    void initiate_produtoraDesativouTransferencia_rejeitaComConflito() {
        setUp();
        UUID buyerUserId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        Event event = eventOf(eventId);
        event.setHolderNameChangeEnabled(false);
        Ticket ticket = ticketOf(eventId, buyerUserId);

        when(ticketRepository.findById(ticket.getId())).thenReturn(Optional.of(ticket));
        when(eventRepository.findById(eventId)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> service.initiate(ticket.getId(), buyerUserId, "novo@teste.com"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("não permite");
    }

    @Test
    void initiate_jaExisteConvitePendente_rejeitaComConflito() {
        setUp();
        UUID buyerUserId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        Event event = eventOf(eventId);
        Ticket ticket = ticketOf(eventId, buyerUserId);

        when(ticketRepository.findById(ticket.getId())).thenReturn(Optional.of(ticket));
        when(eventRepository.findById(eventId)).thenReturn(Optional.of(event));
        when(ticketTransferRepository.existsByOriginalTicketIdAndStatus(ticket.getId(), TicketTransferStatus.PENDING))
                .thenReturn(true);

        assertThatThrownBy(() -> service.initiate(ticket.getId(), buyerUserId, "novo@teste.com"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("pendente");
    }

    private TicketTransfer pendingTransferOf(UUID originalTicketId, UUID initiatedBy, String recipientEmail) {
        TicketTransfer transfer = new TicketTransfer(originalTicketId, initiatedBy, recipientEmail);
        ReflectionTestUtils.setField(transfer, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(transfer, "expiresAt", Instant.now().plus(7, ChronoUnit.DAYS));
        return transfer;
    }

    @Test
    void accept_emailBateComOConviteENomeCompleto_clonaOTicketETransfereOOriginal() {
        setUp();
        UUID eventId = UUID.randomUUID();
        UUID buyerUserId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();
        Ticket original = ticketOf(eventId, buyerUserId);
        TicketTransfer transfer = pendingTransferOf(original.getId(), buyerUserId, "ana@teste.com");

        User recipient = new User("Ana Silva", "ana@teste.com", "hash");
        ReflectionTestUtils.setField(recipient, "id", recipientId);

        when(ticketTransferRepository.findByToken(transfer.getToken())).thenReturn(Optional.of(transfer));
        when(userRepository.findById(recipientId)).thenReturn(Optional.of(recipient));
        when(ticketRepository.findById(original.getId())).thenReturn(Optional.of(original));
        when(ticketTransferRepository.markAcceptedIfPending(transfer.getToken())).thenReturn(1);

        service.accept(transfer.getToken(), recipientId);

        ArgumentCaptor<Ticket> captor = ArgumentCaptor.forClass(Ticket.class);
        verify(ticketRepository).save(captor.capture());
        Ticket clone = captor.getValue();
        assertThat(clone.getHolderUserId()).isEqualTo(recipientId);
        assertThat(clone.getHolderName()).isEqualTo("Ana Silva");
        assertThat(clone.getCode()).isNotEqualTo(original.getCode());
        assertThat(clone.getStatus()).isEqualTo(TicketStatus.VALID);

        assertThat(original.getStatus()).isEqualTo(TicketStatus.TRANSFERRED);
        assertThat(original.getSupersededByTicketId()).isEqualTo(clone.getId());
        // status ACCEPTED é gravado direto no banco via update atômico (markAcceptedIfPending) —
        // o objeto TicketTransfer em memória (mock) não reflete isso, então a prova é a chamada em si.
        verify(ticketTransferRepository).markAcceptedIfPending(transfer.getToken());
    }

    /**
     * Regressão: Hibernate agrupa o flush por tipo de operação (todo INSERT antes de todo UPDATE),
     * então sem o saveAndFlush(original) explícito ANTES do save(clone), o clone (VALID) era inserido
     * enquanto o original ainda estava VALID no banco — os dois colidiam no índice único parcial
     * ux_tickets_order_sequence_active (violação real em produção: "duplicate key value violates
     * unique constraint").
     */
    @Test
    void accept_marcaOriginalComoTransferredEFlushaAntesDeInserirOClone() {
        setUp();
        UUID eventId = UUID.randomUUID();
        UUID buyerUserId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();
        Ticket original = ticketOf(eventId, buyerUserId);
        TicketTransfer transfer = pendingTransferOf(original.getId(), buyerUserId, "ana@teste.com");

        User recipient = new User("Ana Silva", "ana@teste.com", "hash");
        ReflectionTestUtils.setField(recipient, "id", recipientId);

        when(ticketTransferRepository.findByToken(transfer.getToken())).thenReturn(Optional.of(transfer));
        when(userRepository.findById(recipientId)).thenReturn(Optional.of(recipient));
        when(ticketRepository.findById(original.getId())).thenReturn(Optional.of(original));
        when(ticketTransferRepository.markAcceptedIfPending(transfer.getToken())).thenReturn(1);

        service.accept(transfer.getToken(), recipientId);

        InOrder order = inOrder(ticketRepository);
        order.verify(ticketRepository).saveAndFlush(original);
        order.verify(ticketRepository).save(any(Ticket.class));
    }

    @Test
    void accept_conviteReivindicadoPorOutraChamadaConcorrente_rejeitaComConflitoSemClonarDeNovo() {
        setUp();
        UUID eventId = UUID.randomUUID();
        UUID buyerUserId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();
        Ticket original = ticketOf(eventId, buyerUserId);
        TicketTransfer transfer = pendingTransferOf(original.getId(), buyerUserId, "ana@teste.com");

        User recipient = new User("Ana Silva", "ana@teste.com", "hash");
        ReflectionTestUtils.setField(recipient, "id", recipientId);

        when(ticketTransferRepository.findByToken(transfer.getToken())).thenReturn(Optional.of(transfer));
        when(userRepository.findById(recipientId)).thenReturn(Optional.of(recipient));
        when(ticketRepository.findById(original.getId())).thenReturn(Optional.of(original));
        // 0 linhas afetadas — outra chamada já aceitou este convite entre a checagem de status e aqui.
        when(ticketTransferRepository.markAcceptedIfPending(transfer.getToken())).thenReturn(0);

        assertThatThrownBy(() -> service.accept(transfer.getToken(), recipientId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("não está mais pendente");

        verify(ticketRepository, never()).save(any(Ticket.class));
        verify(ticketRepository, never()).saveAndFlush(any(Ticket.class));
    }

    @Test
    void accept_emailDaContaLogadaDiferenteDoConvite_negaAcesso() {
        setUp();
        UUID recipientId = UUID.randomUUID();
        TicketTransfer transfer = pendingTransferOf(UUID.randomUUID(), UUID.randomUUID(), "convidado@teste.com");
        User loggedIn = new User("Outra Pessoa", "outra@teste.com", "hash");
        ReflectionTestUtils.setField(loggedIn, "id", recipientId);

        when(ticketTransferRepository.findByToken(transfer.getToken())).thenReturn(Optional.of(transfer));
        when(userRepository.findById(recipientId)).thenReturn(Optional.of(loggedIn));

        assertThatThrownBy(() -> service.accept(transfer.getToken(), recipientId))
                .isInstanceOf(AccessDeniedException.class);
        verify(ticketRepository, never()).save(any());
    }

    @Test
    void accept_nomeDaContaSemSobrenome_rejeitaCom400() {
        setUp();
        UUID recipientId = UUID.randomUUID();
        TicketTransfer transfer = pendingTransferOf(UUID.randomUUID(), UUID.randomUUID(), "ana@teste.com");
        User recipient = new User("Ana", "ana@teste.com", "hash");
        ReflectionTestUtils.setField(recipient, "id", recipientId);

        when(ticketTransferRepository.findByToken(transfer.getToken())).thenReturn(Optional.of(transfer));
        when(userRepository.findById(recipientId)).thenReturn(Optional.of(recipient));

        assertThatThrownBy(() -> service.accept(transfer.getToken(), recipientId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("nome e sobrenome");
    }

    @Test
    void accept_conviteExpirado_rejeitaComConflito() {
        setUp();
        TicketTransfer transfer = pendingTransferOf(UUID.randomUUID(), UUID.randomUUID(), "ana@teste.com");
        ReflectionTestUtils.setField(transfer, "expiresAt", Instant.now().minus(1, ChronoUnit.DAYS));
        when(ticketTransferRepository.findByToken(transfer.getToken())).thenReturn(Optional.of(transfer));

        assertThatThrownBy(() -> service.accept(transfer.getToken(), UUID.randomUUID()))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("expirou");
    }

    @Test
    void accept_conviteJaAceito_rejeitaComConflito() {
        setUp();
        TicketTransfer transfer = pendingTransferOf(UUID.randomUUID(), UUID.randomUUID(), "ana@teste.com");
        transfer.accept();
        when(ticketTransferRepository.findByToken(transfer.getToken())).thenReturn(Optional.of(transfer));

        assertThatThrownBy(() -> service.accept(transfer.getToken(), UUID.randomUUID()))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("pendente");
    }

    @Test
    void accept_ticketNaoEstaMaisValido_rejeitaComConflito() {
        setUp();
        UUID recipientId = UUID.randomUUID();
        Ticket original = ticketOf(UUID.randomUUID(), UUID.randomUUID());
        original.setStatus(TicketStatus.USED);
        TicketTransfer transfer = pendingTransferOf(original.getId(), UUID.randomUUID(), "ana@teste.com");
        User recipient = new User("Ana Silva", "ana@teste.com", "hash");
        ReflectionTestUtils.setField(recipient, "id", recipientId);

        when(ticketTransferRepository.findByToken(transfer.getToken())).thenReturn(Optional.of(transfer));
        when(userRepository.findById(recipientId)).thenReturn(Optional.of(recipient));
        when(ticketRepository.findById(original.getId())).thenReturn(Optional.of(original));

        assertThatThrownBy(() -> service.accept(transfer.getToken(), recipientId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("não está mais disponível");
    }

    @Test
    void cancel_iniciador_cancelaComSucesso() {
        setUp();
        UUID initiatorId = UUID.randomUUID();
        TicketTransfer transfer = pendingTransferOf(UUID.randomUUID(), initiatorId, "ana@teste.com");
        when(ticketTransferRepository.findByToken(transfer.getToken())).thenReturn(Optional.of(transfer));

        service.cancel(transfer.getToken(), initiatorId);

        assertThat(transfer.getStatus()).isEqualTo(TicketTransferStatus.CANCELLED);
    }

    @Test
    void cancel_naoEQuemIniciou_negaAcesso() {
        setUp();
        TicketTransfer transfer = pendingTransferOf(UUID.randomUUID(), UUID.randomUUID(), "ana@teste.com");
        when(ticketTransferRepository.findByToken(transfer.getToken())).thenReturn(Optional.of(transfer));

        assertThatThrownBy(() -> service.cancel(transfer.getToken(), UUID.randomUUID()))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(transfer.getStatus()).isEqualTo(TicketTransferStatus.PENDING);
    }

    @Test
    void getPublicDetails_conviteValido_indicaQuePodeAceitar() {
        setUp();
        UUID eventId = UUID.randomUUID();
        Event event = eventOf(eventId);
        Ticket original = ticketOf(eventId, UUID.randomUUID());
        TicketTransfer transfer = pendingTransferOf(original.getId(), UUID.randomUUID(), "ana@teste.com");

        when(ticketTransferRepository.findByToken(transfer.getToken())).thenReturn(Optional.of(transfer));
        when(ticketRepository.findById(original.getId())).thenReturn(Optional.of(original));
        when(eventRepository.findById(eventId)).thenReturn(Optional.of(event));
        when(ticketTypeRepository.findById(original.getTicketTypeId())).thenReturn(Optional.empty());
        when(userRepository.existsByEmail("ana@teste.com")).thenReturn(false);

        TicketTransferDetailsOutput details = service.getPublicDetails(transfer.getToken());

        assertThat(details.eventName()).isEqualTo("Show Teste");
        assertThat(details.canAccept()).isTrue();
        assertThat(details.recipientHasAccount()).isFalse();
        assertThat(details.expired()).isFalse();
    }
}
