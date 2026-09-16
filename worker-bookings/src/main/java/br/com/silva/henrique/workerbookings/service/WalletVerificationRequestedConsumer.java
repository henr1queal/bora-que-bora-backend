package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.WalletVerificationRepository;
import br.com.silva.henrique.workerbookings.domain.WalletVerificationView;
import br.com.silva.henrique.workerbookings.payment.CheckoutSession;
import br.com.silva.henrique.workerbookings.payment.PaymentGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

/**
 * Migrado de Kafka pra Redis Streams no mesmo padrão do resto do serviço — assinado por
 * stream.StreamSubscriptions. Cria o checkout de teste de verdade na Asaas, com split real pro
 * walletId que a produtora acabou de vincular (ver CompanyService.requestWalletVerification, no
 * core-api).
 */
@Service
public class WalletVerificationRequestedConsumer {

    public static final String STREAM = "stream:wallet-verification-requested";
    public static final String GROUP = "wallet-verification-group-1";

    private static final Logger log = LoggerFactory.getLogger(WalletVerificationRequestedConsumer.class);

    /** Mensagens de erro de gateway (Asaas) podem vir bem mais longas que isso — nunca deixar estourar a coluna. */
    private static final int FAILURE_REASON_MAX_LENGTH = 255;

    private final ObjectMapper objectMapper;
    private final WalletVerificationRepository walletVerificationRepository;
    private final PaymentGateway paymentGateway;
    private final BigDecimal asaasFixedFee;
    private final BigDecimal minPlatformMargin;

    public WalletVerificationRequestedConsumer(ObjectMapper objectMapper,
                                                WalletVerificationRepository walletVerificationRepository,
                                                PaymentGateway paymentGateway,
                                                @Value("${pricing.asaas-fixed-fee}") BigDecimal asaasFixedFee,
                                                @Value("${pricing.min-platform-margin}") BigDecimal minPlatformMargin) {
        this.objectMapper = objectMapper;
        this.walletVerificationRepository = walletVerificationRepository;
        this.paymentGateway = paymentGateway;
        this.asaasFixedFee = asaasFixedFee;
        this.minPlatformMargin = minPlatformMargin;
    }

    @Transactional
    public void onWalletVerificationRequested(String jsonMessage) {
        Map<?, ?> payload = objectMapper.readValue(jsonMessage, Map.class);
        UUID verificationId = UUID.fromString((String) payload.get("walletVerificationId"));

        WalletVerificationView verification = walletVerificationRepository.findById(verificationId).orElse(null);
        if (verification == null) {
            log.warn("WalletVerification {} não encontrada — ignorando.", verificationId);
            return;
        }
        if (!"PENDING_CHECKOUT".equals(verification.getStatus())) {
            log.info("WalletVerification {} já processada (status atual: {}) — ignorando reentrega.",
                    verificationId, verification.getStatus());
            return;
        }

        // A Asaas desconta a tarifa fixa dela (ASAAS_FIXED_FEE) do valor cobrado ANTES de aplicar o
        // split — o split precisa ser menor que (valor - tarifa fixa), nunca sobre o valor bruto.
        // Mesma regra de viabilidade usada em BatchService.requireViablePrice, só que aqui a "taxa de
        // serviço" retida pela plataforma é fixa (tarifa + margem mínima), não percentual.
        BigDecimal producerAmount = verification.getAmount().subtract(asaasFixedFee).subtract(minPlatformMargin);

        try {
            CheckoutSession session = paymentGateway.createCheckout(verification.getId(), verification.getAmount(),
                    producerAmount, verification.getWalletIdSnapshot(), null,
                    "Teste de recebimento — confirmação do walletId da produtora");
            walletVerificationRepository.markCheckoutCreated(verification.getId(), session.checkoutId(), session.paymentUrl());
            log.info("Checkout de teste {} criado pra WalletVerification {} (walletId {}).",
                    session.checkoutId(), verification.getId(), verification.getWalletIdSnapshot());
        } catch (RuntimeException ex) {
            log.error("Falha ao criar checkout de teste pra WalletVerification {} (walletId {}): {}",
                    verification.getId(), verification.getWalletIdSnapshot(), ex.getMessage(), ex);
            walletVerificationRepository.markFailed(verification.getId(), truncate(ex.getMessage()));
        }
    }

    private static String truncate(String message) {
        if (message == null) {
            return "Erro desconhecido.";
        }
        return message.length() > FAILURE_REASON_MAX_LENGTH ? message.substring(0, FAILURE_REASON_MAX_LENGTH) : message;
    }
}
