package br.com.silva.henrique.workerbookings.email;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * E-mail nunca pode derrubar o fluxo de pagamento/estorno — falha de envio só loga, não propaga.
 */
@Component
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final JavaMailSender mailSender;
    private final String from;
    private final String frontendOrigin;

    public EmailService(JavaMailSender mailSender, @Value("${app.mail-from}") String from,
                         @Value("${app.frontend-origin}") String frontendOrigin) {
        this.mailSender = mailSender;
        this.from = from;
        // FRONTEND_ORIGIN pode vir com várias origens separadas por vírgula (pro CORS do core-api
        // aceitar "com/sem www", por exemplo) — aqui só faz sentido UMA URL nos links do e-mail.
        this.frontendOrigin = frontendOrigin.split(",")[0].strip();
    }

    public void sendPurchaseConfirmed(String toEmail, int quantity, BigDecimal totalAmount) {
        send(toEmail, "Pagamento confirmado — Bora que bora", """
                Seu pagamento foi confirmado!

                %dx ingresso — total R$ %s

                Veja seus ingressos em %s/pedidos
                """.formatted(quantity, totalAmount, frontendOrigin));
    }

    public void sendRefundCompleted(String toEmail, BigDecimal totalAmount) {
        send(toEmail, "Estorno concluído — Bora que bora", """
                Seu estorno de R$ %s foi concluído.

                O valor deve aparecer na sua fatura ou conta em alguns dias, conforme o meio de pagamento usado na compra.
                """.formatted(totalAmount));
    }

    /** Comprador se autoatende no estorno sem passar pela produtora — ela precisa saber que o valor saiu da conta dela. */
    public void sendRefundNotice(String toEmail, BigDecimal totalAmount, String eventName) {
        send(toEmail, "Estorno processado — Bora que bora", """
                Um comprador solicitou e recebeu o estorno automático de um ingresso do evento "%s".

                Valor estornado: R$ %s (revertido da sua conta, incluindo o valor do split, se aplicável).

                Isso acontece automaticamente dentro do prazo de cancelamento do comprador — nenhuma ação é necessária.
                """.formatted(eventName, totalAmount));
    }

    public void sendRefundFailed(String toEmail) {
        send(toEmail, "Estorno pendente — Bora que bora", """
                Tentamos processar o estorno do seu pedido, mas houve uma falha no processamento.

                Nossa equipe já foi notificada. Se não for resolvido em breve, entre em contato conosco.
                """);
    }

    private void send(String toEmail, String subject, String body) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(toEmail);
            message.setSubject(subject);
            message.setText(body);
            mailSender.send(message);
        } catch (RuntimeException e) {
            log.warn("Falha ao enviar e-mail pra {}: {}", toEmail, e.getMessage());
        }
    }
}
