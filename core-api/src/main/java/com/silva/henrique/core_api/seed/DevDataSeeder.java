package com.silva.henrique.core_api.seed;

import com.silva.henrique.core_api.domain.batch.Batch;
import com.silva.henrique.core_api.domain.batch.BatchRepository;
import com.silva.henrique.core_api.domain.company.Company;
import com.silva.henrique.core_api.domain.company.CompanyRepository;
import com.silva.henrique.core_api.domain.event.AgeRating;
import com.silva.henrique.core_api.domain.event.BrazilianState;
import com.silva.henrique.core_api.domain.event.Event;
import com.silva.henrique.core_api.domain.event.EventRepository;
import com.silva.henrique.core_api.domain.tickettype.TicketType;
import com.silva.henrique.core_api.domain.tickettype.TicketTypeRepository;
import com.silva.henrique.core_api.domain.user.User;
import com.silva.henrique.core_api.domain.user.UserRepository;
import com.silva.henrique.core_api.redis.BatchRedisPublisher;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Só roda no profile dev: garante um usuário/produtora/evento de teste prontos pra usar assim que o
 * banco sobe (inclusive depois de um reset de volume). Reaproveita imagens já existentes no bucket da
 * OCI em vez de fazer upload de novo — só precisam ser URLs públicas válidas, não importa o id na key.
 */
@Component
@Profile("dev")
public class DevDataSeeder implements CommandLineRunner {

    private static final String SEED_EMAIL = "demo@boraquebora.dev";
    private static final String SEED_PASSWORD = "Demo1234!";
    private static final String SEED_IMAGE_URL =
            "https://objectstorage.sa-vinhedo-1.oraclecloud.com/n/axbkech0nzzv/b/bucket-bora-que-bora/o/events/01a04632-3e49-70f3-9ff6-c156fd6b9996/full.webp";
    private static final String SEED_IMAGE_THUMBNAIL_URL =
            "https://objectstorage.sa-vinhedo-1.oraclecloud.com/n/axbkech0nzzv/b/bucket-bora-que-bora/o/events/01a04632-3e49-70f3-9ff6-c156fd6b9996/thumbnail.webp";

    private final UserRepository userRepository;
    private final CompanyRepository companyRepository;
    private final EventRepository eventRepository;
    private final TicketTypeRepository ticketTypeRepository;
    private final BatchRepository batchRepository;
    private final PasswordEncoder passwordEncoder;
    private final BatchRedisPublisher batchRedisPublisher;

    public DevDataSeeder(UserRepository userRepository, CompanyRepository companyRepository,
                          EventRepository eventRepository, TicketTypeRepository ticketTypeRepository,
                          BatchRepository batchRepository, PasswordEncoder passwordEncoder,
                          BatchRedisPublisher batchRedisPublisher) {
        this.userRepository = userRepository;
        this.companyRepository = companyRepository;
        this.eventRepository = eventRepository;
        this.ticketTypeRepository = ticketTypeRepository;
        this.batchRepository = batchRepository;
        this.passwordEncoder = passwordEncoder;
        this.batchRedisPublisher = batchRedisPublisher;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.existsByEmail(SEED_EMAIL)) {
            return;
        }

        User user = new User("Produtora Demo", SEED_EMAIL, passwordEncoder.encode(SEED_PASSWORD));
        userRepository.save(user);

        Company company = new Company(user.getId(), "Produtora Demo", "00000000000191",
                "contato@boraquebora.dev", "82999999999");
        company.linkAsaasWallet("wallet-demo-seed");
        companyRepository.save(company);

        Event event = new Event(company.getId(), "Show Demo",
                "<p>Evento de demonstração criado automaticamente pelo seeder de dev.</p>",
                BrazilianState.AL, "Maceió", "Praça Sinimbu", Instant.now().plus(30, ChronoUnit.DAYS));
        event.setAgeRating(AgeRating.SIXTEEN);
        event.linkImages(SEED_IMAGE_URL, SEED_IMAGE_THUMBNAIL_URL);
        eventRepository.save(event);

        TicketType ticketType = new TicketType(event.getId(), "Pista", 0);
        ticketTypeRepository.save(ticketType);

        Batch batch = new Batch(ticketType.getId(), "1º Lote", 1, new BigDecimal("50.00"), 100, null, null);
        batch.activate();
        batchRepository.save(batch);
        batchRedisPublisher.publishActiveBatch(batch);

        event.approve();
        eventRepository.save(event);

        seedExtraEventsForPagination(company);
    }

    /** Só serve pra ter volume suficiente pra testar paginação (catálogo público e "Meus eventos"). */
    private void seedExtraEventsForPagination(Company company) {
        String[] names = {
                "Noite de Forró", "Festival de Verão", "Stand-up Comedy Night", "Show Acústico",
                "Baile Eletrônico", "Sunset Session", "Rock in Praça", "Festa Junina Fora de Época",
                "Samba no Terraço", "Trap House", "Reggae na Praia", "Sertanejo Universitário",
                "Noite do Pagode", "Festival Indie", "Show de Encerramento", "Carnaval Fora de Época",
                "Funk Explosion", "Jazz & Blues Night", "Tributo aos Anos 80", "Rave na Serra",
                "Feira de Música Autoral", "Show Beneficente", "Virada Cultural", "Encontro de DJs",
        };
        String[][] cityState = {
                {"Maceió", "AL"}, {"Recife", "PE"}, {"Salvador", "BA"}, {"Fortaleza", "CE"},
                {"João Pessoa", "PB"}, {"Natal", "RN"}, {"Aracaju", "SE"}, {"São Luís", "MA"},
        };

        for (int i = 0; i < names.length; i++) {
            String[] location = cityState[i % cityState.length];
            Event extraEvent = new Event(company.getId(), names[i],
                    "<p>Evento de demonstração criado automaticamente pelo seeder de dev.</p>",
                    BrazilianState.valueOf(location[1]), location[0], "Praça Central",
                    Instant.now().plus(30L + i * 3, ChronoUnit.DAYS));
            extraEvent.setAgeRating(AgeRating.values()[i % AgeRating.values().length]);
            extraEvent.linkImages(SEED_IMAGE_URL, SEED_IMAGE_THUMBNAIL_URL);
            eventRepository.save(extraEvent);

            TicketType extraTicketType = new TicketType(extraEvent.getId(), "Pista", 0);
            ticketTypeRepository.save(extraTicketType);

            Batch extraBatch = new Batch(extraTicketType.getId(), "1º Lote", 1, new BigDecimal("50.00"), 100, null, null);
            extraBatch.activate();
            batchRepository.save(extraBatch);
            batchRedisPublisher.publishActiveBatch(extraBatch);

            extraEvent.approve();
            eventRepository.save(extraEvent);
        }
    }
}
