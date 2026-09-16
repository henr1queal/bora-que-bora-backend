package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.CompanyWalletRepository;
import br.com.silva.henrique.workerbookings.domain.CompanyWalletView;
import br.com.silva.henrique.workerbookings.domain.EventCompanyRepository;
import br.com.silva.henrique.workerbookings.domain.EventCompanyView;
import br.com.silva.henrique.workerbookings.domain.Order;
import br.com.silva.henrique.workerbookings.domain.TicketTypeRepository;
import br.com.silva.henrique.workerbookings.domain.TicketTypeView;
import br.com.silva.henrique.workerbookings.domain.User;
import br.com.silva.henrique.workerbookings.domain.UserRepository;
import br.com.silva.henrique.workerbookings.email.EmailService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventCancellationNotificationServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private EventCompanyRepository eventCompanyRepository;
    @Mock
    private TicketTypeRepository ticketTypeRepository;
    @Mock
    private CompanyWalletRepository companyWalletRepository;
    @Mock
    private EmailService emailService;

    private EventCancellationNotificationService service;

    private Order orderOf(UUID buyerId, UUID ticketTypeId, String status, BigDecimal total) {
        Order order = new Order(UUID.randomUUID(), UUID.randomUUID(), ticketTypeId, UUID.randomUUID(), buyerId,
                1, total, total, BigDecimal.ZERO, total, status, "checkout-1",
                "https://sandbox.asaas.com/checkout/1", "11144477735", null);
        return order;
    }

    @Test
    void notifyAffected_agrupaPorCompradorEMandaUmResumoPraProdutora() {
        service = new EventCancellationNotificationService(userRepository, eventCompanyRepository,
                ticketTypeRepository, companyWalletRepository, emailService);

        UUID eventId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        UUID ticketTypeId = UUID.randomUUID();

        Order refunded = orderOf(buyerId, ticketTypeId, "REFUNDED", BigDecimal.TEN);
        Order cancelledPending = orderOf(buyerId, ticketTypeId, "CANCELLED", BigDecimal.valueOf(20));

        EventCompanyView event = new EventCompanyView();
        ReflectionTestUtils.setField(event, "id", eventId);
        ReflectionTestUtils.setField(event, "companyId", companyId);
        ReflectionTestUtils.setField(event, "name", "Show Teste");
        when(eventCompanyRepository.findById(eventId)).thenReturn(Optional.of(event));

        TicketTypeView ticketType = new TicketTypeView();
        ReflectionTestUtils.setField(ticketType, "id", ticketTypeId);
        ReflectionTestUtils.setField(ticketType, "name", "Pista");
        when(ticketTypeRepository.findAllById(any())).thenReturn(List.of(ticketType));

        User buyer = new User();
        ReflectionTestUtils.setField(buyer, "id", buyerId);
        ReflectionTestUtils.setField(buyer, "email", "comprador@teste.com");
        when(userRepository.findAllById(any())).thenReturn(List.of(buyer));

        CompanyWalletView company = new CompanyWalletView();
        ReflectionTestUtils.setField(company, "id", companyId);
        ReflectionTestUtils.setField(company, "contactEmail", "produtora@teste.com");
        when(companyWalletRepository.findById(companyId)).thenReturn(Optional.of(company));

        service.notifyAffected(eventId, List.of(refunded, cancelledPending));

        verify(emailService).sendEventCancellationSummaryToBuyer(eq("comprador@teste.com"), eq("Show Teste"), anyList());
        verify(emailService).sendEventCancellationSummaryToProducer("produtora@teste.com", "Show Teste", 1,
                BigDecimal.TEN, 0, 1);
    }

    @Test
    void notifyAffected_compradorSemEmail_naoTentaEnviar() {
        service = new EventCancellationNotificationService(userRepository, eventCompanyRepository,
                ticketTypeRepository, companyWalletRepository, emailService);

        UUID eventId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        Order order = orderOf(buyerId, UUID.randomUUID(), "REFUNDED", BigDecimal.TEN);

        when(eventCompanyRepository.findById(eventId)).thenReturn(Optional.empty());
        when(ticketTypeRepository.findAllById(any())).thenReturn(List.of());
        User buyerSemEmail = new User();
        ReflectionTestUtils.setField(buyerSemEmail, "id", buyerId);
        when(userRepository.findAllById(any())).thenReturn(List.of(buyerSemEmail));

        service.notifyAffected(eventId, List.of(order));

        verify(emailService, never()).sendEventCancellationSummaryToBuyer(any(), any(), any());
    }

    @Test
    void notifyAffected_listaVazia_naoFazNada() {
        service = new EventCancellationNotificationService(userRepository, eventCompanyRepository,
                ticketTypeRepository, companyWalletRepository, emailService);

        service.notifyAffected(UUID.randomUUID(), List.of());

        verify(eventCompanyRepository, never()).findById(any());
        verify(emailService, never()).sendEventCancellationSummaryToBuyer(any(), any(), any());
        verify(emailService, never())
                .sendEventCancellationSummaryToProducer(any(), any(), anyInt(), any(), anyInt(), anyInt());
    }
}
