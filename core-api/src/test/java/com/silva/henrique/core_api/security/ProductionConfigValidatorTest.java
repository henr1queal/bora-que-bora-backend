package com.silva.henrique.core_api.security;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;

class ProductionConfigValidatorTest {

    private ListAppender<ILoggingEvent> appender;
    private Logger logger;

    @BeforeEach
    void setUp() {
        logger = (Logger) LoggerFactory.getLogger(ProductionConfigValidator.class);
        appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(appender);
    }

    @Test
    void profileDev_naoAvisaMesmoComConfigDeDev() {
        ProductionConfigValidator.checkAndWarn(true, false, "", "http://localhost:3000", "", "");

        assertThat(appender.list).isEmpty();
    }

    @Test
    void foraDoDev_cookieInseguro_avisa() {
        ProductionConfigValidator.checkAndWarn(false, false, ".boraquebora.com.br", "https://boraquebora.com.br", "user", "pass");

        assertThat(appender.list).anyMatch(event -> event.getFormattedMessage().contains("COOKIE_SECURE=false"));
    }

    @Test
    void foraDoDev_cookieDomainVazio_avisa() {
        ProductionConfigValidator.checkAndWarn(false, true, "", "https://boraquebora.com.br", "user", "pass");

        assertThat(appender.list).anyMatch(event -> event.getFormattedMessage().contains("COOKIE_DOMAIN"));
    }

    @Test
    void foraDoDev_frontendOriginLocalhost_avisa() {
        ProductionConfigValidator.checkAndWarn(false, true, ".boraquebora.com.br", "http://localhost:3000", "user", "pass");

        assertThat(appender.list).anyMatch(event -> event.getFormattedMessage().contains("FRONTEND_ORIGIN"));
    }

    @Test
    void foraDoDev_credenciaisSmtpAusentes_avisa() {
        ProductionConfigValidator.checkAndWarn(false, true, ".boraquebora.com.br", "https://boraquebora.com.br", "", "");

        assertThat(appender.list).anyMatch(event -> event.getFormattedMessage().contains("BREVO_SMTP"));
    }

    @Test
    void foraDoDev_configCorreta_naoAvisa() {
        ProductionConfigValidator.checkAndWarn(false, true, ".boraquebora.com.br", "https://boraquebora.com.br", "user", "pass");

        assertThat(appender.list).isEmpty();
    }
}
