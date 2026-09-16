package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.WalletVerificationRepository;
import br.com.silva.henrique.workerbookings.domain.WalletVerificationView;
import br.com.silva.henrique.workerbookings.payment.PaymentGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * É só um teste — o valor pago pela produtora pra confirmar o walletId nunca deve ficar retido.
 * Espera uma folga curta depois da confirmação (tempo do split assentar do lado da Asaas, mesmo
 * cuidado empírico já aplicado ao restante do fluxo de pagamento) e estorna sozinho.
 */
@Component
public class WalletVerificationRefundJob {

    private static final Logger log = LoggerFactory.getLogger(WalletVerificationRefundJob.class);

    private final WalletVerificationRepository walletVerificationRepository;
    private final PaymentGateway paymentGateway;
    private final long refundDelayMinutes;

    public WalletVerificationRefundJob(WalletVerificationRepository walletVerificationRepository,
                                        PaymentGateway paymentGateway,
                                        @Value("${wallet-verification.refund-delay-minutes}") long refundDelayMinutes) {
        this.walletVerificationRepository = walletVerificationRepository;
        this.paymentGateway = paymentGateway;
        this.refundDelayMinutes = refundDelayMinutes;
    }

    @Scheduled(fixedDelayString = "${wallet-verification.refund-check-interval-ms}")
    public void refundConfirmedTestPayments() {
        Instant cutoff = Instant.now().minus(refundDelayMinutes, ChronoUnit.MINUTES);
        List<WalletVerificationView> paid = walletVerificationRepository.findByStatusAndPaidAtBefore("PAID", cutoff);

        for (WalletVerificationView verification : paid) {
            refundOne(verification);
        }
    }

    @Transactional
    void refundOne(WalletVerificationView verification) {
        String paymentId = verification.getAsaasPaymentId();
        if (paymentId == null) {
            try {
                paymentId = paymentGateway.resolvePaymentId(verification.getAsaasCheckoutId());
                walletVerificationRepository.setPaymentReference(verification.getId(), paymentId);
            } catch (RuntimeException e) {
                log.warn("Não foi possível resolver o payment id do teste {} agora — tenta de novo no próximo ciclo.",
                        verification.getId(), e);
                return;
            }
        }

        var result = paymentGateway.refund(verification.getId(), paymentId, verification.getAmount());
        if (!result.success()) {
            log.error("Falha ao estornar automaticamente o teste de recebimento {} (payment {}): {} — tenta de novo " +
                    "no próximo ciclo.", verification.getId(), paymentId, result.message());
            return;
        }

        if (walletVerificationRepository.markRefunded(verification.getId()) == 0) {
            log.info("Teste {} já não estava mais PAID (processado por outro caminho) — ignorando.", verification.getId());
            return;
        }
        log.info("Teste de recebimento {} estornado automaticamente (payment {}).", verification.getId(), paymentId);
    }
}
