package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.BatchStockRepository;
import br.com.silva.henrique.workerbookings.domain.BatchStockView;
import br.com.silva.henrique.workerbookings.domain.CompanyWalletRepository;
import br.com.silva.henrique.workerbookings.domain.CompanyWalletView;
import br.com.silva.henrique.workerbookings.domain.EventCompanyRepository;
import br.com.silva.henrique.workerbookings.domain.EventCompanyView;
import br.com.silva.henrique.workerbookings.domain.Order;
import br.com.silva.henrique.workerbookings.domain.OrderRepository;
import br.com.silva.henrique.workerbookings.domain.User;
import br.com.silva.henrique.workerbookings.domain.UserRepository;
import br.com.silva.henrique.workerbookings.email.EmailService;
import br.com.silva.henrique.workerbookings.payment.PaymentGateway;
import br.com.silva.henrique.workerbookings.payment.PaymentResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefundServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private PaymentGateway paymentGateway;

    @Mock
    private UserRepository userRepository;

    @Mock
    private EmailService emailService;

    @Mock
    private EventCompanyRepository eventCompanyRepository;

    @Mock
    private CompanyWalletRepository companyWalletRepository;

    @Mock
    private BatchStockRepository batchStockRepository;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @InjectMocks
    private RefundService refundService;

    private Order paidOrder(String paymentReference) {
        Order order = new Order(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), 1, BigDecimal.TEN, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.TEN, "PAID",
                "checkout-123", "https://sandbox.asaas.com/checkout/123", "11144477735", null);
        order.setPaymentReference(paymentReference);
        return order;
    }

    private User buyerOf(Order order) {
        User buyer = new User();
        ReflectionTestUtils.setField(buyer, "id", order.getBuyerUserId());
        ReflectionTestUtils.setField(buyer, "email", "comprador@teste.com");
        return buyer;
    }

    /** Deixa os stubs de produtora prontos (usados só quando o estorno é bem-sucedido). */
    private void stubProducer(Order order, String contactEmail) {
        UUID companyId = UUID.randomUUID();
        EventCompanyView event = new EventCompanyView();
        ReflectionTestUtils.setField(event, "id", order.getEventId());
        ReflectionTestUtils.setField(event, "companyId", companyId);
        ReflectionTestUtils.setField(event, "name", "Show Teste");
        CompanyWalletView company = new CompanyWalletView();
        ReflectionTestUtils.setField(company, "id", companyId);
        ReflectionTestUtils.setField(company, "contactEmail", contactEmail);
        lenient().when(eventCompanyRepository.findById(order.getEventId())).thenReturn(Optional.of(event));
        lenient().when(companyWalletRepository.findById(companyId)).thenReturn(Optional.of(company));
    }

    @Test
    void refundOne_usaPaymentReferenceJaResolvido_semChamarResolvePaymentId() {
        Order order = paidOrder("pay_abc123");
        when(paymentGateway.refund(order.getId(), "pay_abc123", order.getTotalAmount()))
                .thenReturn(new PaymentResult(true, "pay_abc123", "ok"));
        when(userRepository.findById(order.getBuyerUserId())).thenReturn(Optional.of(buyerOf(order)));
        stubProducer(order, "produtora@teste.com");

        refundService.refundOne(order);

        assertThat(order.getStatus()).isEqualTo("REFUNDED");
        verify(paymentGateway, never()).resolvePaymentId(anyString());
        verify(orderRepository).save(order);
        verify(emailService).sendRefundCompleted("comprador@teste.com", order.getTotalAmount());
        verify(emailService).sendRefundNotice("produtora@teste.com", order.getTotalAmount(), "Show Teste");
    }

    @Test
    void refundOne_sucesso_semEmailDeContatoNaProdutora_naoTentaEnviar() {
        Order order = paidOrder("pay_abc123");
        when(paymentGateway.refund(order.getId(), "pay_abc123", order.getTotalAmount()))
                .thenReturn(new PaymentResult(true, "pay_abc123", "ok"));
        when(userRepository.findById(order.getBuyerUserId())).thenReturn(Optional.of(buyerOf(order)));
        stubProducer(order, null);

        refundService.refundOne(order);

        verify(emailService, never()).sendRefundNotice(any(), any(), any());
    }

    @Test
    void refundOne_paymentReferenceNulo_resolveAntesDeEstornar() {
        Order order = paidOrder(null);
        when(paymentGateway.resolvePaymentId("checkout-123")).thenReturn("pay_resolved");
        when(paymentGateway.refund(order.getId(), "pay_resolved", order.getTotalAmount()))
                .thenReturn(new PaymentResult(true, "pay_resolved", "ok"));

        refundService.refundOne(order);

        assertThat(order.getPaymentReference()).isEqualTo("pay_resolved");
        assertThat(order.getStatus()).isEqualTo("REFUNDED");
        verify(paymentGateway).resolvePaymentId("checkout-123");
        verify(orderRepository).save(order);
    }

    @Test
    void refundOne_gatewayRetornaFalha_marcaRefundFailed() {
        Order order = paidOrder("pay_abc123");
        when(paymentGateway.refund(any(), anyString(), any()))
                .thenReturn(new PaymentResult(false, "pay_abc123", "erro qualquer"));
        when(userRepository.findById(order.getBuyerUserId())).thenReturn(Optional.of(buyerOf(order)));

        refundService.refundOne(order);

        assertThat(order.getStatus()).isEqualTo("REFUND_FAILED");
        verify(orderRepository).save(order);
        verify(emailService).sendRefundFailed("comprador@teste.com");
        verify(emailService, never()).sendRefundNotice(any(), any(), any());
        verify(eventCompanyRepository, never()).findById(any());
    }

    @Test
    void refundOne_sucesso_comLoteAtivo_devolveEstoqueNoLoteAtivoNaoNoOriginal() {
        Order order = paidOrder("pay_abc123");
        when(paymentGateway.refund(order.getId(), "pay_abc123", order.getTotalAmount()))
                .thenReturn(new PaymentResult(true, "pay_abc123", "ok"));
        lenient().when(userRepository.findById(any())).thenReturn(Optional.empty());
        lenient().when(eventCompanyRepository.findById(any())).thenReturn(Optional.empty());

        UUID activeBatchId = UUID.randomUUID();
        BatchStockView activeBatch = new BatchStockView();
        ReflectionTestUtils.setField(activeBatch, "id", activeBatchId);
        when(batchStockRepository.findFirstByTicketTypeIdAndStatus(order.getTicketTypeId(), "ACTIVE"))
                .thenReturn(Optional.of(activeBatch));
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        refundService.refundOne(order);

        verify(batchStockRepository).incrementAvailable(activeBatchId, order.getQuantity());
        verify(valueOperations).increment("batch:" + activeBatchId + ":available", order.getQuantity());
        // nunca mexe no lote original do pedido — só no que está ativo agora
        verify(batchStockRepository, never()).incrementAvailable(order.getBatchId(), order.getQuantity());
    }

    @Test
    void refundOne_sucesso_semLoteAtivoNemEsgotado_naoIncrementaNadaSemQuebrar() {
        Order order = paidOrder("pay_abc123");
        when(paymentGateway.refund(order.getId(), "pay_abc123", order.getTotalAmount()))
                .thenReturn(new PaymentResult(true, "pay_abc123", "ok"));
        lenient().when(userRepository.findById(any())).thenReturn(Optional.empty());
        lenient().when(eventCompanyRepository.findById(any())).thenReturn(Optional.empty());
        when(batchStockRepository.findFirstByTicketTypeIdAndStatus(order.getTicketTypeId(), "ACTIVE"))
                .thenReturn(Optional.empty());
        when(batchStockRepository.findFirstByTicketTypeIdAndStatusOrderBySequenceDesc(order.getTicketTypeId(), "SOLD_OUT"))
                .thenReturn(Optional.empty());

        refundService.refundOne(order);

        verify(batchStockRepository, never()).incrementAvailable(any(), anyInt());
        verify(batchStockRepository, never()).reopenAndIncrementAvailable(any(), anyInt());
        verify(redisTemplate, never()).opsForValue();
    }

    /**
     * Regressão: tipo de ingresso esgotado por completo (todos os lotes SOLD_OUT, nenhum ACTIVE) —
     * o estorno tinha que reabrir o lote de sequência mais alta (o último que vendia antes de
     * zerar), não só creditar em silêncio sem reabrir nada (bug real relatado em produção: painel
     * mostrava "X/Y disponíveis" mas o badge continuava "Esgotado" e o comprador via "nenhum lote
     * disponível", porque o status nunca voltava pra ACTIVE).
     */
    @Test
    void refundOne_sucesso_semLoteAtivoComLoteEsgotado_reabreOLoteDeSequenciaMaisAlta() {
        Order order = paidOrder("pay_abc123");
        when(paymentGateway.refund(order.getId(), "pay_abc123", order.getTotalAmount()))
                .thenReturn(new PaymentResult(true, "pay_abc123", "ok"));
        lenient().when(userRepository.findById(any())).thenReturn(Optional.empty());
        lenient().when(eventCompanyRepository.findById(any())).thenReturn(Optional.empty());
        when(batchStockRepository.findFirstByTicketTypeIdAndStatus(order.getTicketTypeId(), "ACTIVE"))
                .thenReturn(Optional.empty());

        UUID lastSoldOutId = UUID.randomUUID();
        BatchStockView lastSoldOut = new BatchStockView();
        ReflectionTestUtils.setField(lastSoldOut, "id", lastSoldOutId);
        ReflectionTestUtils.setField(lastSoldOut, "price", new BigDecimal("30.99"));
        when(batchStockRepository.findFirstByTicketTypeIdAndStatusOrderBySequenceDesc(order.getTicketTypeId(), "SOLD_OUT"))
                .thenReturn(Optional.of(lastSoldOut));
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        refundService.refundOne(order);

        verify(batchStockRepository).reopenAndIncrementAvailable(lastSoldOutId, order.getQuantity());
        verify(batchStockRepository, never()).incrementAvailable(any(), anyInt());
        verify(valueOperations).set("batch:" + lastSoldOutId + ":price", "30.99");
        verify(valueOperations).increment("batch:" + lastSoldOutId + ":available", order.getQuantity());
        verify(valueOperations).set("ticketType:" + order.getTicketTypeId() + ":activeBatch", lastSoldOutId.toString());
    }

    @Test
    void refundOne_gatewayLancaExcecao_marcaRefundFailedSemPropagar() {
        Order order = paidOrder("pay_abc123");
        when(paymentGateway.refund(any(), anyString(), any())).thenThrow(new RuntimeException("timeout"));

        refundService.refundOne(order);

        assertThat(order.getStatus()).isEqualTo("REFUND_FAILED");
        verify(orderRepository).save(order);
    }
}
