package br.com.silva.henrique.workerbookings.email;

/**
 * Template HTML compartilhado por todo e-mail transacional — sem motor de template (Thymeleaf/
 * Freemarker), só texto formatado com CSS inline (obrigatório pra funcionar em cliente de e-mail).
 * Duplicado em core-api (sem módulo Maven compartilhado entre os serviços — mesmo padrão já aceito
 * no projeto pra SERVICE_FEE_PERCENTAGE) — qualquer mudança de visual precisa ser replicada lá.
 */
final class EmailTemplate {

    private static final String PRIMARY = "#7C3AED";
    private static final String CTA = "#F97316";
    private static final String TEXT = "#1f2937";
    private static final String MUTED = "#6b7280";
    private static final String BORDER = "#e5e7eb";
    private static final String BACKGROUND = "#f8fafc";

    private EmailTemplate() {
    }

    static String wrap(String title, String bodyHtml) {
        return """
                <!doctype html>
                <html lang="pt-BR">
                  <body style="margin:0;padding:0;background-color:%s;font-family:Arial,Helvetica,sans-serif;">
                    <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="background-color:%s;padding:24px 0;">
                      <tr>
                        <td align="center">
                          <table role="presentation" width="480" cellpadding="0" cellspacing="0" style="background-color:#ffffff;border-radius:12px;overflow:hidden;border:1px solid %s;max-width:480px;">
                            <tr>
                              <td style="background-color:%s;padding:20px 32px;">
                                <span style="color:#ffffff;font-size:18px;font-weight:700;">Bora que bora</span>
                              </td>
                            </tr>
                            <tr>
                              <td style="padding:32px;color:%s;font-size:15px;line-height:1.6;">
                                <h1 style="margin:0 0 16px;font-size:20px;color:#111827;">%s</h1>
                                %s
                              </td>
                            </tr>
                            <tr>
                              <td style="padding:20px 32px;background-color:%s;border-top:1px solid %s;color:%s;font-size:12px;">
                                Você recebeu este e-mail porque tem uma conta ou evento na Bora que bora.
                              </td>
                            </tr>
                          </table>
                        </td>
                      </tr>
                    </table>
                  </body>
                </html>
                """.formatted(BACKGROUND, BACKGROUND, BORDER, PRIMARY, TEXT, title, bodyHtml, BACKGROUND, BORDER, MUTED);
    }

    static String paragraph(String innerHtml) {
        return "<p style=\"margin:0 0 12px;\">" + innerHtml + "</p>";
    }

    /** Uma linha de lista (ex: resumo de pedidos afetados por cancelamento de evento). */
    static String listItem(String innerHtml) {
        return "<li style=\"margin:0 0 6px;\">" + innerHtml + "</li>";
    }

    static String list(String itemsHtml) {
        return "<ul style=\"margin:0 0 12px;padding-left:20px;\">" + itemsHtml + "</ul>";
    }

    static String button(String href, String label) {
        return """
                <table role="presentation" cellpadding="0" cellspacing="0" style="margin:8px 0 20px;">
                  <tr>
                    <td style="background-color:%s;border-radius:8px;">
                      <a href="%s" style="display:inline-block;padding:12px 24px;color:#ffffff;font-weight:600;text-decoration:none;font-size:14px;">%s</a>
                    </td>
                  </tr>
                </table>
                """.formatted(CTA, href, label);
    }

    /** Todo texto vindo de dado do usuário (nome de evento, tipo de ingresso, etc.) passa por aqui antes de virar HTML. */
    static String escape(String text) {
        if (text == null) {
            return "";
        }
        return text
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
