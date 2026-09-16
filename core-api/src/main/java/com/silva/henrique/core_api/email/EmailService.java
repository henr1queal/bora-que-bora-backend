package com.silva.henrique.core_api.email;

import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/** Falha de envio nunca derruba a ação principal (convite/atribuição já aconteceu) — só loga. */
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

    public void sendEventStaffInvited(String toEmail, String eventName) {
        send(toEmail, "Convite pra validar ingressos — Bora que bora", EmailTemplate.wrap(
                "Convite pra equipe de portaria",
                EmailTemplate.paragraph("Você foi convidado a fazer parte da equipe que valida ingressos do evento "
                        + "<strong>" + EmailTemplate.escape(eventName) + "</strong>.")
                        + EmailTemplate.paragraph("Crie sua conta usando este mesmo e-mail (" + EmailTemplate.escape(toEmail)
                        + ") pra ativar o acesso.")
                        + EmailTemplate.button(frontendOrigin + "/cadastro", "Criar minha conta")));
    }

    public void sendEventStaffAssigned(String toEmail, String eventName) {
        send(toEmail, "Você foi adicionado à equipe — Bora que bora", EmailTemplate.wrap(
                "Você já faz parte da equipe",
                EmailTemplate.paragraph("Você já pode validar os ingressos do evento "
                        + "<strong>" + EmailTemplate.escape(eventName) + "</strong>.")
                        + EmailTemplate.button(frontendOrigin + "/painel/portaria", "Ir para a portaria")));
    }

    public void sendPasswordReset(String toEmail, String token) {
        send(toEmail, "Redefinir senha — Bora que bora", EmailTemplate.wrap(
                "Redefinir sua senha",
                EmailTemplate.paragraph("Recebemos um pedido pra redefinir sua senha. O link abaixo expira em 45 minutos.")
                        + EmailTemplate.button(frontendOrigin + "/redefinir-senha?token=" + token, "Redefinir senha")
                        + EmailTemplate.paragraph("Se você não pediu isso, ignore este e-mail — sua senha continua a mesma.")));
    }

    public void sendEventApproved(String toEmail, String eventName) {
        send(toEmail, "Evento aprovado — Bora que bora", EmailTemplate.wrap(
                "Seu evento foi aprovado!",
                EmailTemplate.paragraph("Seu evento <strong>" + EmailTemplate.escape(eventName) + "</strong> foi revisado "
                        + "e aprovado — já está publicado e visível no catálogo.")
                        + EmailTemplate.button(frontendOrigin + "/painel", "Ver no painel")));
    }

    public void sendEventRejected(String toEmail, String eventName, String reason) {
        send(toEmail, "Evento não aprovado — Bora que bora", EmailTemplate.wrap(
                "Seu evento não foi aprovado",
                EmailTemplate.paragraph("Seu evento <strong>" + EmailTemplate.escape(eventName) + "</strong> não foi "
                        + "aprovado na revisão.")
                        + EmailTemplate.paragraph("<strong>Motivo:</strong> " + EmailTemplate.escape(reason))
                        + EmailTemplate.paragraph("Você pode corrigir e enviar para revisão novamente pelo painel.")
                        + EmailTemplate.button(frontendOrigin + "/painel", "Ir para o painel")));
    }

    /**
     * O link já leva pra tela de aceite — se recipientHasAccount for falso, o próprio frontend
     * detecta a falta de sessão e manda pro cadastro (com e-mail pré-preenchido) antes de voltar
     * pra cá, sem precisar de um texto de e-mail diferente por caso.
     */
    public void sendTicketTransferInvite(String toEmail, String eventName, String acceptLink, boolean recipientHasAccount) {
        send(toEmail, "Você recebeu um ingresso — Bora que bora", EmailTemplate.wrap(
                "Você recebeu um ingresso!",
                EmailTemplate.paragraph("Alguém quer transferir pra você a titularidade de um ingresso do evento "
                        + "<strong>" + EmailTemplate.escape(eventName) + "</strong>.")
                        + EmailTemplate.paragraph(recipientHasAccount
                        ? "Entre na sua conta com este e-mail (" + EmailTemplate.escape(toEmail) + ") pra aceitar."
                        : "Crie uma conta com este e-mail (" + EmailTemplate.escape(toEmail) + ") pra aceitar — "
                        + "é rápido.")
                        + EmailTemplate.button(acceptLink, "Ver ingresso e aceitar")
                        + EmailTemplate.paragraph("Se você não esperava este convite, é só ignorar este e-mail.")));
    }

    /** Avisa quem iniciou a transferência que o novo titular aceitou — a titularidade já mudou de fato. */
    public void sendTicketTransferAccepted(String toEmail, String newHolderName) {
        send(toEmail, "Transferência de ingresso concluída — Bora que bora", EmailTemplate.wrap(
                "Transferência concluída",
                EmailTemplate.paragraph("<strong>" + EmailTemplate.escape(newHolderName) + "</strong> aceitou a "
                        + "transferência e agora é o titular deste ingresso.")
                        + EmailTemplate.paragraph("O QR code antigo não vale mais para entrada — só o novo titular "
                        + "consegue validar na portaria a partir de agora.")));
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
