package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.domain.company.Company;
import com.silva.henrique.core_api.domain.company.CompanyRepository;
import com.silva.henrique.core_api.domain.companymember.CompanyMember;
import com.silva.henrique.core_api.domain.companymember.CompanyMemberRepository;
import com.silva.henrique.core_api.domain.companymember.CompanyMemberStatus;
import com.silva.henrique.core_api.domain.event.BrazilianState;
import com.silva.henrique.core_api.domain.event.Event;
import com.silva.henrique.core_api.domain.event.EventRepository;
import com.silva.henrique.core_api.domain.eventstaff.EventStaffRepository;
import com.silva.henrique.core_api.domain.ticket.Ticket;
import com.silva.henrique.core_api.domain.ticket.TicketRepository;
import com.silva.henrique.core_api.domain.ticket.TicketStatus;
import com.silva.henrique.core_api.domain.tickettype.TicketType;
import com.silva.henrique.core_api.domain.tickettype.TicketTypeRepository;
import com.silva.henrique.core_api.domain.user.User;
import com.silva.henrique.core_api.domain.user.UserRepository;
import com.silva.henrique.core_api.domain.user.UserRole;
import com.silva.henrique.core_api.security.AuthenticatedPrincipal;
import com.silva.henrique.core_api.ticket.TicketPdfService;
import com.silva.henrique.core_api.web.dto.TicketOutput;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TicketServiceTest {

    @Mock
    private TicketRepository ticketRepository;
    @Mock
    private EventRepository eventRepository;
    @Mock
    private TicketTypeRepository ticketTypeRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private CompanyRepository companyRepository;
    @Mock
    private CompanyMemberRepository companyMemberRepository;
    @Mock
    private EventStaffRepository eventStaffRepository;
    @Mock
    private TicketPdfService ticketPdfService;

    private TicketService ticketService;

    @BeforeEach
    void setUp() {
        ticketService = new TicketService(ticketRepository, eventRepository, ticketTypeRepository, userRepository,
                companyRepository, companyMemberRepository, eventStaffRepository, ticketPdfService,
                "http://localhost:3000");
    }

    private void loginAs(UserRole role) {
        var principal = new AuthenticatedPrincipal(UUID.randomUUID(), null, role);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, java.util.List.of()));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    /** Portão aberto por padrão — os testes de checkin aqui são sobre outra coisa, não sobre o portão em si. */
    private Event eventOf(UUID companyId) {
        Event event = new Event(companyId, "Show Teste", "<p>x</p>", BrazilianState.AL, "Maceió", "Rua X",
                Instant.now().plus(30, java.time.temporal.ChronoUnit.DAYS));
        ReflectionTestUtils.setField(event, "id", UUID.randomUUID());
        event.openGates();
        return event;
    }

    private CompanyMember activeMemberOf(UUID companyId) {
        CompanyMember member = new CompanyMember(companyId, "staff@teste.com");
        ReflectionTestUtils.setField(member, "id", UUID.randomUUID());
        member.activate(UUID.randomUUID());
        return member;
    }

    @Test
    void generateForOrder_pedidoNovo_criaUmTicketPorUnidade() {
        UUID orderId = UUID.randomUUID();
        when(ticketRepository.existsByOrderId(orderId)).thenReturn(false);

        ticketService.generateForOrder(orderId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), 3, "11144477735", List.of("Ana", "Bruno", "Carla"));

        verify(ticketRepository, times(3)).save(any(Ticket.class));
    }

    @Test
    void generateForOrder_pedidoJaTemTickets_naoDuplica() {
        UUID orderId = UUID.randomUUID();
        when(ticketRepository.existsByOrderId(orderId)).thenReturn(true);

        ticketService.generateForOrder(orderId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), 3, "11144477735", List.of("Ana", "Bruno", "Carla"));

        verify(ticketRepository, never()).save(any());
    }

    @Test
    void generateForOrder_atribuiCadaHolderNamePelaSequencia() {
        UUID orderId = UUID.randomUUID();
        when(ticketRepository.existsByOrderId(orderId)).thenReturn(false);

        ticketService.generateForOrder(orderId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), 2, "11144477735", List.of("Ana Silva", "Bruno Costa"));

        ArgumentCaptor<Ticket> captor = ArgumentCaptor.forClass(Ticket.class);
        verify(ticketRepository, times(2)).save(captor.capture());
        List<Ticket> saved = captor.getAllValues();
        assertThat(saved.get(0).getHolderName()).isEqualTo("Ana Silva");
        assertThat(saved.get(1).getHolderName()).isEqualTo("Bruno Costa");
    }

    @Test
    void generateForOrder_holderNamesComTamanhoDiferenteDaQuantidade_naoAtribuiENaoQuebra() {
        UUID orderId = UUID.randomUUID();
        when(ticketRepository.existsByOrderId(orderId)).thenReturn(false);

        ticketService.generateForOrder(orderId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), 2, "11144477735", List.of("Só um nome"));

        ArgumentCaptor<Ticket> captor = ArgumentCaptor.forClass(Ticket.class);
        verify(ticketRepository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues()).allSatisfy(t -> assertThat(t.getHolderName()).isNull());
    }

    @Test
    void generateForOrder_holderNamesNulo_naoAtribuiENaoQuebra() {
        UUID orderId = UUID.randomUUID();
        when(ticketRepository.existsByOrderId(orderId)).thenReturn(false);

        ticketService.generateForOrder(orderId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), 2, "11144477735", null);

        ArgumentCaptor<Ticket> captor = ArgumentCaptor.forClass(Ticket.class);
        verify(ticketRepository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues()).allSatisfy(t -> assertThat(t.getHolderName()).isNull());
    }

    @Test
    void lookupByCode_donoDaEmpresa_devolveDadosSemValidar() {
        UUID ownerId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        UUID buyerUserId = UUID.randomUUID();
        Event event = eventOf(companyId);
        Ticket ticket = new Ticket(UUID.randomUUID(), event.getId(), UUID.randomUUID(), UUID.randomUUID(),
                buyerUserId, 2, "abc123", "11144477735", "Titular Um");
        ReflectionTestUtils.setField(ticket, "id", UUID.randomUUID());

        User buyer = new User("Comprador Teste", "comprador@teste.com", "hash");
        ReflectionTestUtils.setField(buyer, "id", buyerUserId);

        TicketType ticketType = new TicketType(event.getId(), "Pista", 0);
        ReflectionTestUtils.setField(ticketType, "id", ticket.getTicketTypeId());

        when(ticketRepository.findByCode("abc123")).thenReturn(Optional.of(ticket));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));
        when(companyRepository.findById(companyId))
                .thenReturn(Optional.of(new Company(ownerId, "X", null, "a@a.com", "1")));
        when(ticketTypeRepository.findById(ticket.getTicketTypeId())).thenReturn(Optional.of(ticketType));
        when(userRepository.findById(buyerUserId)).thenReturn(Optional.of(buyer));
        Ticket otherSequence = new Ticket(ticket.getOrderId(), event.getId(), UUID.randomUUID(), UUID.randomUUID(),
                buyerUserId, 1, "abc999", "11144477735");
        when(ticketRepository.findByOrderIdOrderBySequenceInOrder(ticket.getOrderId()))
                .thenReturn(List.of(otherSequence, ticket));

        var lookup = ticketService.lookupByCode("abc123", ownerId);

        assertThat(lookup.holderName()).isEqualTo("Titular Um");
        assertThat(lookup.buyerName()).isEqualTo("Comprador Teste");
        assertThat(lookup.ticketTypeName()).isEqualTo("Pista");
        assertThat(lookup.status()).isEqualTo(com.silva.henrique.core_api.domain.ticket.TicketStatus.VALID);
        assertThat(lookup.sequenceInOrder()).isEqualTo(2);
        assertThat(lookup.totalInOrder()).isEqualTo(2);
        verify(ticketRepository, never()).markUsedIfValid(any(), any());
    }

    @Test
    void lookupByCode_usuarioNaoAutorizado_negaAcesso() {
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId);
        Ticket ticket = new Ticket(UUID.randomUUID(), event.getId(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), 1, "abc123", "11144477735");
        when(ticketRepository.findByCode("abc123")).thenReturn(Optional.of(ticket));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));
        when(companyRepository.findById(companyId))
                .thenReturn(Optional.of(new Company(UUID.randomUUID(), "X", null, "a@a.com", "1")));

        assertThatThrownBy(() -> ticketService.lookupByCode("abc123", UUID.randomUUID()))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void lookupByCode_codigoInexistente_retorna404() {
        when(ticketRepository.findByCode("naoexiste")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> ticketService.lookupByCode("naoexiste", UUID.randomUUID()))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("não encontrado");
    }

    @Test
    void checkin_donoDaEmpresa_validaComSucesso() {
        UUID ownerId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId);
        Ticket ticket = new Ticket(UUID.randomUUID(), event.getId(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), 1, "abc123", "11144477735");

        when(ticketRepository.findByCode("abc123")).thenReturn(Optional.of(ticket));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));
        when(companyRepository.findById(companyId)).thenReturn(Optional.of(new Company(ownerId, "X", null, "a@a.com", "1")));
        when(ticketRepository.markUsedIfValid("abc123", ownerId)).thenReturn(1);

        ticketService.checkin("abc123", ownerId);

        verify(ticketRepository).markUsedIfValid("abc123", ownerId);
    }

    @Test
    void checkin_portaoFechado_rejeitaSemValidar() {
        UUID ownerId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId);
        event.closeGates();
        Ticket ticket = new Ticket(UUID.randomUUID(), event.getId(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), 1, "abc123", "11144477735");

        when(ticketRepository.findByCode("abc123")).thenReturn(Optional.of(ticket));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));
        when(companyRepository.findById(companyId)).thenReturn(Optional.of(new Company(ownerId, "X", null, "a@a.com", "1")));

        assertThatThrownBy(() -> ticketService.checkin("abc123", ownerId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Portão fechado");

        verify(ticketRepository, never()).markUsedIfValid(any(), any());
    }

    @Test
    void checkin_staffAtribuidoAEsteEvento_validaComSucesso() {
        UUID staffUserId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId);
        Ticket ticket = new Ticket(UUID.randomUUID(), event.getId(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), 1, "abc123", "11144477735");
        CompanyMember member = activeMemberOf(companyId);

        when(ticketRepository.findByCode("abc123")).thenReturn(Optional.of(ticket));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));
        when(companyRepository.findById(companyId))
                .thenReturn(Optional.of(new Company(UUID.randomUUID(), "X", null, "a@a.com", "1")));
        when(companyMemberRepository.findByCompanyIdAndUserIdAndStatus(companyId, staffUserId, CompanyMemberStatus.ACTIVE))
                .thenReturn(Optional.of(member));
        when(eventStaffRepository.existsByEventIdAndCompanyMemberId(event.getId(), member.getId())).thenReturn(true);
        when(ticketRepository.markUsedIfValid("abc123", staffUserId)).thenReturn(1);

        ticketService.checkin("abc123", staffUserId);

        verify(ticketRepository).markUsedIfValid("abc123", staffUserId);
    }

    @Test
    void checkin_staffAtivoDaEmpresaMasNaoAtribuidoAEsteEvento_negaAcesso() {
        // prova a correção da vulnerabilidade: staff ACTIVE da empresa, mas sem EventStaff pra ESTE evento
        loginAs(UserRole.USER);
        UUID staffUserId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId);
        Ticket ticket = new Ticket(UUID.randomUUID(), event.getId(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), 1, "abc123", "11144477735");
        CompanyMember member = activeMemberOf(companyId);

        when(ticketRepository.findByCode("abc123")).thenReturn(Optional.of(ticket));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));
        when(companyRepository.findById(companyId))
                .thenReturn(Optional.of(new Company(UUID.randomUUID(), "X", null, "a@a.com", "1")));
        when(companyMemberRepository.findByCompanyIdAndUserIdAndStatus(companyId, staffUserId, CompanyMemberStatus.ACTIVE))
                .thenReturn(Optional.of(member));
        when(eventStaffRepository.existsByEventIdAndCompanyMemberId(event.getId(), member.getId())).thenReturn(false);

        assertThatThrownBy(() -> ticketService.checkin("abc123", staffUserId))
                .isInstanceOf(AccessDeniedException.class);

        verify(ticketRepository, never()).markUsedIfValid(any(), any());
    }

    @Test
    void checkin_usuarioNaoAutorizado_negaAcessoSemMarcarUsado() {
        loginAs(UserRole.USER);
        UUID intrusoId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId);
        Ticket ticket = new Ticket(UUID.randomUUID(), event.getId(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), 1, "abc123", "11144477735");

        when(ticketRepository.findByCode("abc123")).thenReturn(Optional.of(ticket));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));
        when(companyRepository.findById(companyId))
                .thenReturn(Optional.of(new Company(UUID.randomUUID(), "X", null, "a@a.com", "1")));

        assertThatThrownBy(() -> ticketService.checkin("abc123", intrusoId))
                .isInstanceOf(AccessDeniedException.class);

        verify(ticketRepository, never()).markUsedIfValid(any(), any());
    }

    @Test
    void checkin_ingressoJaUsado_retorna409ComMensagemClara() {
        UUID ownerId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId);
        Ticket ticket = new Ticket(UUID.randomUUID(), event.getId(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), 1, "abc123", "11144477735");
        ticket.setStatus(TicketStatus.USED);

        when(ticketRepository.findByCode("abc123")).thenReturn(Optional.of(ticket));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));
        when(companyRepository.findById(companyId)).thenReturn(Optional.of(new Company(ownerId, "X", null, "a@a.com", "1")));
        when(ticketRepository.markUsedIfValid("abc123", ownerId)).thenReturn(0);

        assertThatThrownBy(() -> ticketService.checkin("abc123", ownerId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("já foi utilizado");
    }

    @Test
    void checkin_ingressoCancelado_retorna409() {
        UUID ownerId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId);
        Ticket ticket = new Ticket(UUID.randomUUID(), event.getId(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), 1, "abc123", "11144477735");
        ticket.setStatus(TicketStatus.CANCELLED);

        when(ticketRepository.findByCode("abc123")).thenReturn(Optional.of(ticket));
        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));
        when(companyRepository.findById(companyId)).thenReturn(Optional.of(new Company(ownerId, "X", null, "a@a.com", "1")));
        when(ticketRepository.markUsedIfValid("abc123", ownerId)).thenReturn(0);

        assertThatThrownBy(() -> ticketService.checkin("abc123", ownerId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("cancelado");
    }

    @Test
    void listForOrder_naoEDoComprador_negaAcesso() {
        UUID orderId = UUID.randomUUID();
        UUID buyerUserId = UUID.randomUUID();
        UUID outroUserId = UUID.randomUUID();
        Ticket ticket = new Ticket(orderId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), buyerUserId, 1,
                "abc", "11144477735");
        when(ticketRepository.findByOrderIdOrderBySequenceInOrder(orderId)).thenReturn(List.of(ticket));

        assertThatThrownBy(() -> ticketService.listForOrder(orderId, outroUserId))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void listForOrder_comprador_retornaOsTickets() {
        UUID orderId = UUID.randomUUID();
        UUID buyerUserId = UUID.randomUUID();
        Ticket ticket = new Ticket(orderId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), buyerUserId, 1,
                "abc", "11144477735");
        when(ticketRepository.findByOrderIdOrderBySequenceInOrder(orderId)).thenReturn(List.of(ticket));

        List<TicketOutput> result = ticketService.listForOrder(orderId, buyerUserId);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).code()).isEqualTo("abc");
        assertThat(result.get(0).mine()).isTrue();
    }

    @Test
    void listForOrder_ingressoTransferidoUmaVez_mostraSoUmaLinhaSemAcaoPraOComprador() {
        UUID orderId = UUID.randomUUID();
        UUID buyerUserId = UUID.randomUUID();
        UUID recipientUserId = UUID.randomUUID();
        Ticket original = new Ticket(orderId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), buyerUserId, 1,
                "code-a", "11144477735");
        ReflectionTestUtils.setField(original, "id", UUID.randomUUID());
        Ticket clone = Ticket.cloneForTransfer(original, "code-b", recipientUserId, "Recebedor");
        ReflectionTestUtils.setField(clone, "id", UUID.randomUUID());
        original.transferTo(clone.getId());

        when(ticketRepository.findByOrderIdOrderBySequenceInOrder(orderId)).thenReturn(List.of(original, clone));
        when(ticketRepository.findById(clone.getId())).thenReturn(Optional.of(clone));

        List<TicketOutput> result = ticketService.listForOrder(orderId, buyerUserId);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).code()).isEqualTo("code-a");
        assertThat(result.get(0).status()).isEqualTo(TicketStatus.TRANSFERRED);
        assertThat(result.get(0).holderName()).isEqualTo("Recebedor");
    }

    @Test
    void listForOrder_cadeiaDeDoisRepasses_mostraSoUmaLinhaComOTitularAtual() {
        UUID orderId = UUID.randomUUID();
        UUID buyerUserId = UUID.randomUUID();
        UUID recipient1Id = UUID.randomUUID();
        UUID recipient2Id = UUID.randomUUID();
        Ticket a = new Ticket(orderId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), buyerUserId, 1,
                "code-a", "11144477735");
        ReflectionTestUtils.setField(a, "id", UUID.randomUUID());
        Ticket b = Ticket.cloneForTransfer(a, "code-b", recipient1Id, "Primeiro Recebedor");
        ReflectionTestUtils.setField(b, "id", UUID.randomUUID());
        a.transferTo(b.getId());
        Ticket c = Ticket.cloneForTransfer(b, "code-c", recipient2Id, "Segundo Recebedor");
        ReflectionTestUtils.setField(c, "id", UUID.randomUUID());
        b.transferTo(c.getId());

        when(ticketRepository.findByOrderIdOrderBySequenceInOrder(orderId)).thenReturn(List.of(a, b, c));
        when(ticketRepository.findById(c.getId())).thenReturn(Optional.of(c));

        List<TicketOutput> result = ticketService.listForOrder(orderId, buyerUserId);

        // só o elo B (o que virou TRANSFERRED apontando pro titular atual C) — nunca A (desatualizado) nem C (não é mais do comprador).
        assertThat(result).hasSize(1);
        assertThat(result.get(0).code()).isEqualTo("code-b");
        assertThat(result.get(0).status()).isEqualTo(TicketStatus.TRANSFERRED);
        assertThat(result.get(0).holderName()).isEqualTo("Segundo Recebedor");
    }

    @Test
    void listForDoorControl_filtraPorNomeOuCpf() {
        UUID ownerId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId);

        UUID buyer1Id = UUID.randomUUID();
        UUID buyer2Id = UUID.randomUUID();
        Ticket ticket1 = new Ticket(UUID.randomUUID(), event.getId(), UUID.randomUUID(), UUID.randomUUID(), buyer1Id,
                1, "code1", "11144477735");
        Ticket ticket2 = new Ticket(UUID.randomUUID(), event.getId(), UUID.randomUUID(), UUID.randomUUID(), buyer2Id,
                1, "code2", "22233344455");

        User buyer1 = new User("Ana Silva", "ana@teste.com", "hash");
        User buyer2 = new User("Bruno Costa", "bruno@teste.com", "hash");

        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));
        when(companyRepository.findById(companyId)).thenReturn(Optional.of(new Company(ownerId, "X", null, "a@a.com", "1")));
        when(ticketRepository.findByEventIdOrderByCreatedAtAsc(event.getId())).thenReturn(List.of(ticket1, ticket2));
        when(userRepository.findById(buyer1Id)).thenReturn(Optional.of(buyer1));
        when(userRepository.findById(buyer2Id)).thenReturn(Optional.of(buyer2));

        var byName = ticketService.listForDoorControl(event.getId(), ownerId, "ana");
        assertThat(byName).hasSize(1);
        assertThat(byName.get(0).buyerName()).isEqualTo("Ana Silva");

        var byCpf = ticketService.listForDoorControl(event.getId(), ownerId, "222.333.444-55");
        assertThat(byCpf).hasSize(1);
        assertThat(byCpf.get(0).buyerName()).isEqualTo("Bruno Costa");

        var all = ticketService.listForDoorControl(event.getId(), ownerId, null);
        assertThat(all).hasSize(2);
    }

    @Test
    void listForDoorControl_nuncaListaIngressoTransferido() {
        UUID ownerId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId);

        UUID buyerId = UUID.randomUUID();
        Ticket original = new Ticket(UUID.randomUUID(), event.getId(), UUID.randomUUID(), UUID.randomUUID(), buyerId,
                1, "code-a", "11144477735");
        ReflectionTestUtils.setField(original, "id", UUID.randomUUID());
        Ticket clone = Ticket.cloneForTransfer(original, "code-b", UUID.randomUUID(), "Recebedor");
        ReflectionTestUtils.setField(clone, "id", UUID.randomUUID());
        original.transferTo(clone.getId());

        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));
        when(companyRepository.findById(companyId)).thenReturn(Optional.of(new Company(ownerId, "X", null, "a@a.com", "1")));
        when(ticketRepository.findByEventIdOrderByCreatedAtAsc(event.getId())).thenReturn(List.of(original, clone));
        when(userRepository.findById(buyerId)).thenReturn(Optional.of(new User("Comprador", "c@teste.com", "hash")));

        var result = ticketService.listForDoorControl(event.getId(), ownerId, null);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).status()).isEqualTo(TicketStatus.VALID);
    }

    @Test
    void listCheckinHistory_soIncluiUsadosEResolveQuemValidou() {
        UUID ownerId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        Event event = eventOf(companyId);

        UUID buyer1Id = UUID.randomUUID();
        UUID buyer2Id = UUID.randomUUID();
        UUID validatorId = UUID.randomUUID();

        Ticket used = new Ticket(UUID.randomUUID(), event.getId(), UUID.randomUUID(), UUID.randomUUID(), buyer1Id,
                1, "code1", "11144477735", "Titular Um");
        used.setStatus(TicketStatus.USED);
        used.setUsedAt(Instant.now());
        used.setUsedByUserId(validatorId);

        Ticket stillValid = new Ticket(UUID.randomUUID(), event.getId(), UUID.randomUUID(), UUID.randomUUID(),
                buyer2Id, 1, "code2", "22233344455");

        User buyer1 = new User("Ana Compradora", "ana@teste.com", "hash");
        ReflectionTestUtils.setField(buyer1, "id", buyer1Id);
        User validator = new User("Bia Portaria", "bia@teste.com", "hash");
        ReflectionTestUtils.setField(validator, "id", validatorId);

        when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));
        when(companyRepository.findById(companyId)).thenReturn(Optional.of(new Company(ownerId, "X", null, "a@a.com", "1")));
        when(ticketRepository.findByEventIdOrderByCreatedAtAsc(event.getId())).thenReturn(List.of(used, stillValid));
        when(userRepository.findAllById(any())).thenReturn(List.of(buyer1, validator));

        var history = ticketService.listCheckinHistory(event.getId(), ownerId, null);

        assertThat(history).hasSize(1);
        assertThat(history.get(0).holderName()).isEqualTo("Titular Um");
        assertThat(history.get(0).buyerName()).isEqualTo("Ana Compradora");
        assertThat(history.get(0).validatedByName()).isEqualTo("Bia Portaria");

        var filtered = ticketService.listCheckinHistory(event.getId(), ownerId, "titular um");
        assertThat(filtered).hasSize(1);

        var noMatch = ticketService.listCheckinHistory(event.getId(), ownerId, "ninguem");
        assertThat(noMatch).isEmpty();
    }

    @Test
    void cancelForOrder_delegaPraORepositorio() {
        UUID orderId = UUID.randomUUID();
        ticketService.cancelForOrder(orderId);
        verify(ticketRepository).cancelAllByOrderId(orderId);
    }

    @Test
    void cancelForEvent_delegaPraORepositorio() {
        UUID eventId = UUID.randomUUID();
        ticketService.cancelForEvent(eventId);
        verify(ticketRepository).cancelAllByEventId(eventId);
    }
}
