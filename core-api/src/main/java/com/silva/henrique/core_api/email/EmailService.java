package com.silva.henrique.core_api.email;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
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
        send(toEmail, "Convite pra validar ingressos — Bora que bora", """
                Você foi convidado a fazer parte da equipe que valida ingressos do evento "%s".

                Crie sua conta em %s/cadastro usando este mesmo e-mail (%s) pra ativar o acesso.
                """.formatted(eventName, frontendOrigin, toEmail));
    }

    public void sendEventStaffAssigned(String toEmail, String eventName) {
        send(toEmail, "Você foi adicionado à equipe — Bora que bora", """
                Você já pode validar os ingressos do evento "%s".

                Acesse %s/painel/portaria pra escanear ou digitar o código do ingresso.
                """.formatted(eventName, frontendOrigin));
    }

    public void sendPasswordReset(String toEmail, String token) {
        send(toEmail, "Redefinir senha — Bora que bora", """
                Recebemos um pedido pra redefinir sua senha.

                Acesse %s/redefinir-senha?token=%s pra criar uma nova senha. O link expira em 45 minutos.

                Se você não pediu isso, ignore este e-mail — sua senha continua a mesma.
                """.formatted(frontendOrigin, token));
    }

    public void sendEventApproved(String toEmail, String eventName) {
        send(toEmail, "Evento aprovado — Bora que bora", """
                Seu evento "%s" foi revisado e aprovado — já está publicado e visível no catálogo.
                """.formatted(eventName));
    }

    public void sendEventRejected(String toEmail, String eventName, String reason) {
        send(toEmail, "Evento não aprovado — Bora que bora", """
                Seu evento "%s" não foi aprovado na revisão.

                Motivo: %s

                Você pode corrigir e enviar para revisão novamente pelo painel.
                """.formatted(eventName, reason));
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
