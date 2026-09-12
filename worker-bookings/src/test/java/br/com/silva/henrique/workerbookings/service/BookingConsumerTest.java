package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.BatchStockRepository;
import br.com.silva.henrique.workerbookings.domain.BatchStockView;
import br.com.silva.henrique.workerbookings.domain.CompanyWalletRepository;
import br.com.silva.henrique.workerbookings.domain.CompanyWalletView;
import br.com.silva.henrique.workerbookings.domain.Order;
import br.com.silva.henrique.workerbookings.domain.OrderRepository;
import br.com.silva.henrique.workerbookings.domain.EventCompanyRepository;
import br.com.silva.henrique.workerbookings.domain.EventCompanyView;
import br.com.silva.henrique.workerbookings.payment.CheckoutSession;
import br.com.silva.henrique.workerbookings.payment.PaymentGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import static org.springframework.http.HttpStatus.BAD_GATEWAY;

@ExtendWith(MockitoExtension.class)
class BookingConsumerTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private BatchStockRepository batchStockRepository;

    @Mock
    private EventCompanyRepository eventCompanyRepository;

    @Mock
    private CompanyWalletRepository companyWalletRepository;

    @Mock
    private PaymentGateway paymentGateway;

    @Mock
    private OrderFailedProducer orderFailedProducer;

    private BookingConsumer consumer;

    private UUID eventId;
    private UUID batchId;
    private UUID companyId;

    @BeforeEach
    void setUp() {
        consumer = new BookingConsumer(new ObjectMapper(), orderRepository, batchStockRepository,
                eventCompanyRepository, companyWalletRepository, paymentGateway, orderFailedProducer, BigDecimal.TEN);

        eventId = UUID.randomUUID();
        batchId = UUID.randomUUID();
        companyId = UUID.randomUUID();
    }

    private BatchStockView batchOf(UUID batchId, BigDecimal price) {
        BatchStockView batch = new BatchStockView();
        ReflectionTestUtils.setField(batch, "id", batchId);
        ReflectionTestUtils.setField(batch, "price", price);
        return batch;
    }

    private EventCompanyView eventOf(UUID eventId, UUID companyId) {
        EventCompanyView event = new EventCompanyView();
        ReflectionTestUtils.setField(event, "id", eventId);
        ReflectionTestUtils.setField(event, "companyId", companyId);
        ReflectionTestUtils.setField(event, "name", "Show Teste");
        return event;
    }

    private CompanyWalletView walletOf(UUID companyId, String walletId) {
        CompanyWalletView wallet = new CompanyWalletView();
        ReflectionTestUtils.setField(wallet, "id", companyId);
        ReflectionTestUtils.setField(wallet, "asaasWalletId", walletId);
        return wallet;
    }

    private String checkoutMessage(UUID reservationId) {
        return """
                {
                  "orderRequestId": "%s",
                  "eventId": "%s",
                  "ticketTypeId": "%s",
                  "batchId": "%s",
                  "quantity": 2,
                  "userId": "%s",
                  "buyerName": "Comprador Teste",
                  "buyerEmail": "comprador@teste.com",
                  "buyerCpfCnpj": "11144477735",
                  "buyerPhone": "82988887777",
                  "buyerAddress": "Rua Teste",
                  "buyerAddressNumber": "10",
                  "buyerPostalCode": "57000000",
                  "buyerProvince": "Centro",
                  "holderNames": ["Fulano de Tal", "Ciclana de Tal"]
                }
                """.formatted(reservationId, eventId, UUID.randomUUID(), batchId, UUID.randomUUID());
    }

    @Test
    void checkoutComGatewayOk_criaPedidoPending() {
        UUID reservationId = UUID.randomUUID();
        when(orderRepository.findBySourceReservationId(reservationId)).thenReturn(Optional.empty());
        when(batchStockRepository.findById(batchId)).thenReturn(Optional.of(batchOf(batchId, BigDecimal.TEN)));
        when(eventCompanyRepository.findById(eventId)).thenReturn(Optional.of(eventOf(eventId, companyId)));
        when(companyWalletRepository.findById(companyId)).thenReturn(Optional.of(walletOf(companyId, "wallet-123")));
        when(paymentGateway.createCheckout(any(), any(), any(), any(), any(), any()))
                .thenReturn(new CheckoutSession("checkout-abc", "https://sandbox.asaas.com/checkout/abc"));

        consumer.consumeMessage(checkoutMessage(reservationId));

        var captor = org.mockito.ArgumentCaptor.forClass(Order.class);
        org.mockito.Mockito.verify(orderRepository).save(captor.capture());
        Order saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo("PENDING");
        assertThat(saved.getAsaasCheckoutId()).isEqualTo("checkout-abc");
        assertThat(saved.getPaymentUrl()).isEqualTo("https://sandbox.asaas.com/checkout/abc");
        assertThat(saved.getHolderNamesJson()).isEqualTo("[\"Fulano de Tal\",\"Ciclana de Tal\"]");
        org.mockito.Mockito.verifyNoInteractions(orderFailedProducer);

        var descriptionCaptor = org.mockito.ArgumentCaptor.forClass(String.class);
        org.mockito.Mockito.verify(paymentGateway)
                .createCheckout(any(), any(), any(), any(), any(), descriptionCaptor.capture());
        assertThat(descriptionCaptor.getValue()).isEqualTo("2x ingresso — Show Teste");
    }

    @Test
    void checkoutComFalhaNoGatewayAsaas_marcaPedidoComoFailedEmVezDeQuebrarOConsumer() {
        UUID reservationId = UUID.randomUUID();
        when(orderRepository.findBySourceReservationId(reservationId)).thenReturn(Optional.empty());
        when(batchStockRepository.findById(batchId)).thenReturn(Optional.of(batchOf(batchId, BigDecimal.TEN)));
        when(eventCompanyRepository.findById(eventId)).thenReturn(Optional.of(eventOf(eventId, companyId)));
        when(companyWalletRepository.findById(companyId)).thenReturn(Optional.of(walletOf(companyId, "wallet-123")));
        when(paymentGateway.createCheckout(any(), any(), any(), any(), any(), any()))
                .thenThrow(new ResponseStatusException(BAD_GATEWAY, "Falha ao criar checkout na Asaas: 401 Unauthorized"));

        consumer.consumeMessage(checkoutMessage(reservationId));

        var captor = org.mockito.ArgumentCaptor.forClass(Order.class);
        org.mockito.Mockito.verify(orderRepository).save(captor.capture());
        Order saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo("FAILED");
        assertThat(saved.getAsaasCheckoutId()).isNull();
        assertThat(saved.getPaymentUrl()).isNull();
        assertThat(saved.getSourceReservationId()).isEqualTo(reservationId);
        assertThat(saved.getHolderNamesJson()).isEqualTo("[\"Fulano de Tal\",\"Ciclana de Tal\"]");
        org.mockito.Mockito.verify(orderFailedProducer).publish(saved.getId(), batchId, 2);
    }

    @Test
    void reservaJaProcessada_ignoraRedeliveryDoKafka() {
        UUID reservationId = UUID.randomUUID();
        when(orderRepository.findBySourceReservationId(reservationId))
                .thenReturn(Optional.of(new Order()));

        consumer.consumeMessage(checkoutMessage(reservationId));

        org.mockito.Mockito.verify(orderRepository, org.mockito.Mockito.never()).save(any());
        org.mockito.Mockito.verifyNoInteractions(paymentGateway);
    }
}
