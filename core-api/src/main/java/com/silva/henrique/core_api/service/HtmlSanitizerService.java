package com.silva.henrique.core_api.service;

import org.owasp.html.HtmlPolicyBuilder;
import org.owasp.html.PolicyFactory;
import org.owasp.html.Sanitizers;
import org.springframework.stereotype.Service;

/**
 * Sanitiza HTML uma única vez, no servidor, na escrita — nunca confia no HTML vindo do client.
 * Depois de sanitizado, o conteúdo salvo é considerado seguro (não resanitiza na leitura).
 */
@Service
public class HtmlSanitizerService {

    private final PolicyFactory policy = Sanitizers.FORMATTING
            .and(Sanitizers.BLOCKS)
            .and(Sanitizers.LINKS)
            .and(new HtmlPolicyBuilder()
                    .allowElements("p", "br", "h1", "h2", "h3", "ul", "ol", "li", "blockquote")
                    .toFactory());

    public String sanitize(String rawHtml) {
        if (rawHtml == null) {
            return null;
        }
        return policy.sanitize(rawHtml);
    }
}
