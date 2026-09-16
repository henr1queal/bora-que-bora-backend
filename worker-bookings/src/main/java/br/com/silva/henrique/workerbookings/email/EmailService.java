package br.com.silva.henrique.workerbookings.email;

import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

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
        send(toEmail, "Pagamento confirmado — Bora que bora", EmailTemplate.wrap(
                "Pagamento confirmado!",
                EmailTemplate.paragraph(quantity + "x ingresso — total <strong>R$ " + totalAmount + "</strong>")
                        + EmailTemplate.button(frontendOrigin + "/pedidos", "Ver meus ingressos")));
    }

    public void sendRefundCompleted(String toEmail, BigDecimal totalAmount) {
        send(toEmail, "Estorno concluído — Bora que bora", EmailTemplate.wrap(
                "Estorno concluído",
                EmailTemplate.paragraph("Seu estorno de <strong>R$ " + totalAmount + "</strong> foi concluído.")
                        + EmailTemplate.paragraph("O valor deve aparecer na sua fatura ou conta em alguns dias, "
                        + "conforme o meio de pagamento usado na compra.")));
    }

    /** Comprador se autoatende no estorno sem passar pela produtora — ela precisa saber que o valor saiu da conta dela. */
    public void sendRefundNotice(String toEmail, BigDecimal totalAmount, String eventName) {
        send(toEmail, "Estorno processado — Bora que bora", EmailTemplate.wrap(
                "Um comprador foi estornado",
                EmailTemplate.paragraph("Um comprador solicitou e recebeu o estorno automático de um ingresso do "
                        + "evento <strong>" + EmailTemplate.escape(eventName) + "</strong>.")
                        + EmailTemplate.paragraph("Valor estornado: <strong>R$ " + totalAmount
                        + "</strong> (revertido da sua conta, incluindo o valor do split, se aplicável).")
                        + EmailTemplate.paragraph("Isso acontece automaticamente dentro do prazo de cancelamento "
                        + "do comprador — nenhuma ação é necessária.")));
    }

    public void sendRefundFailed(String toEmail) {
        send(toEmail, "Estorno pendente — Bora que bora", EmailTemplate.wrap(
                "Estorno pendente",
                EmailTemplate.paragraph("Tentamos processar o estorno do seu pedido, mas houve uma falha no processamento.")
                        + EmailTemplate.paragraph("Nossa equipe já foi notificada. Se não for resolvido em breve, "
                        + "entre em contato conosco.")));
    }

    /** Um e-mail por comprador, com todos os pedidos afetados dele nesse evento — nunca um por pedido. */
    public void sendEventCancellationSummaryToBuyer(String toEmail, String eventName, List<String> orderLines) {
        StringBuilder items = new StringBuilder();
        for (String line : orderLines) {
            items.append(EmailTemplate.listItem(EmailTemplate.escape(line)));
        }
        send(toEmail, "Evento cancelado — Bora que bora", EmailTemplate.wrap(
                "Evento cancelado",
                EmailTemplate.paragraph("O evento <strong>" + EmailTemplate.escape(eventName) + "</strong> foi cancelado.")
                        + EmailTemplate.paragraph("Resumo dos seus pedidos:")
                        + EmailTemplate.list(items.toString())
                        + EmailTemplate.paragraph("Estornos (quando aplicável) seguem o prazo normal de processamento "
                        + "do seu meio de pagamento.")));
    }

    /** Um resumo só pra produtora, mesmo que centenas de pedidos tenham sido afetados. */
    public void sendEventCancellationSummaryToProducer(String toEmail, String eventName, int refundedCount,
                                                        BigDecimal refundedTotal, int refundFailedCount,
                                                        int cancelledPendingCount) {
        send(toEmail, "Resumo do cancelamento — Bora que bora", EmailTemplate.wrap(
                "Resumo do cancelamento",
                EmailTemplate.paragraph("O evento <strong>" + EmailTemplate.escape(eventName) + "</strong> foi "
                        + "cancelado e os pedidos afetados já foram processados.")
                        + EmailTemplate.list(
                        EmailTemplate.listItem(refundedCount + " pedido(s) estornado(s), totalizando <strong>R$ "
                                + refundedTotal + "</strong> (split revertido).")
                                + EmailTemplate.listItem(cancelledPendingCount + " pedido(s) aguardando pagamento "
                                + "foram cancelados (nenhuma cobrança chegou a existir).")
                                + EmailTemplate.listItem(refundFailedCount + " pedido(s) tiveram falha no estorno "
                                + "automático — nossa equipe já foi notificada."))));
    }

    private void send(String toEmail, String subject, String html) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, "UTF-8");
            helper.setFrom(from);
            helper.setTo(toEmail);
            helper.setSubject(subject);
            helper.setText(html, true);
            mailSender.send(message);
        } catch (Exception e) {
            log.warn("Falha ao enviar e-mail pra {}: {}", toEmail, e.getMessage());
        }
    }
}
