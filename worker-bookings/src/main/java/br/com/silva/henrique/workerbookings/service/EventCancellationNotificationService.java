package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.domain.CompanyWalletRepository;
import br.com.silva.henrique.workerbookings.domain.EventCompanyRepository;
import br.com.silva.henrique.workerbookings.domain.EventCompanyView;
import br.com.silva.henrique.workerbookings.domain.Order;
import br.com.silva.henrique.workerbookings.domain.TicketTypeRepository;
import br.com.silva.henrique.workerbookings.domain.TicketTypeView;
import br.com.silva.henrique.workerbookings.domain.User;
import br.com.silva.henrique.workerbookings.domain.UserRepository;
import br.com.silva.henrique.workerbookings.email.EmailService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Agrega os pedidos afetados por um cancelamento de evento e manda UM e-mail por comprador
 * (listando todos os pedidos dele nesse evento) e UM e-mail-resumo pra produtora — em vez de um
 * e-mail por pedido, que desperdiça envio e enche a caixa de entrada em eventos com centenas de
 * pedidos pagos. Estorno avulso (comprador pedindo estorno de 1 pedido em "Meus pedidos") não passa
 * por aqui — continua imediato, 1 e-mail por ação, via RefundService.refundOne.
 */
@Service
public class EventCancellationNotificationService {

    private final UserRepository userRepository;
    private final EventCompanyRepository eventCompanyRepository;
    private final TicketTypeRepository ticketTypeRepository;
    private final CompanyWalletRepository companyWalletRepository;
    private final EmailService emailService;

    public EventCancellationNotificationService(UserRepository userRepository,
                                                 EventCompanyRepository eventCompanyRepository,
                                                 TicketTypeRepository ticketTypeRepository,
                                                 CompanyWalletRepository companyWalletRepository,
                                                 EmailService emailService) {
        this.userRepository = userRepository;
        this.eventCompanyRepository = eventCompanyRepository;
        this.ticketTypeRepository = ticketTypeRepository;
        this.companyWalletRepository = companyWalletRepository;
        this.emailService = emailService;
    }

    /** processedOrders já reflete o status final (REFUNDED/REFUND_FAILED/CANCELLED) de cada um. */
    public void notifyAffected(UUID eventId, List<Order> processedOrders) {
        if (processedOrders.isEmpty()) {
            return;
        }

        String eventName = eventCompanyRepository.findById(eventId).map(EventCompanyView::getName).orElse("Evento");
        Map<UUID, String> ticketTypeNames = ticketTypeRepository
                .findAllById(processedOrders.stream().map(Order::getTicketTypeId).collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(TicketTypeView::getId, TicketTypeView::getName));

        notifyBuyers(eventName, ticketTypeNames, processedOrders);
        notifyProducer(eventId, eventName, processedOrders);
    }

    private void notifyBuyers(String eventName, Map<UUID, String> ticketTypeNames, List<Order> processedOrders) {
        Map<UUID, List<Order>> byBuyer = processedOrders.stream().collect(Collectors.groupingBy(Order::getBuyerUserId));
        Map<UUID, User> buyersById = userRepository.findAllById(byBuyer.keySet()).stream()
                .collect(Collectors.toMap(User::getId, buyer -> buyer));

        byBuyer.forEach((buyerId, orders) -> {
            User buyer = buyersById.get(buyerId);
            if (buyer == null || buyer.getEmail() == null || buyer.getEmail().isBlank()) {
                return;
            }
            List<String> lines = orders.stream()
                    .map(order -> "%dx %s (%s) — %s".formatted(
                            order.getQuantity(),
                            ticketTypeNames.getOrDefault(order.getTicketTypeId(), "Ingresso"),
                            outcomeLabel(order.getStatus()),
                            formatCurrency(order.getTotalAmount())))
                    .toList();
            emailService.sendEventCancellationSummaryToBuyer(buyer.getEmail(), eventName, lines);
        });
    }

    private void notifyProducer(UUID eventId, String eventName, List<Order> processedOrders) {
        eventCompanyRepository.findById(eventId).ifPresent(event ->
                companyWalletRepository.findById(event.getCompanyId()).ifPresent(company -> {
                    if (company.getContactEmail() == null || company.getContactEmail().isBlank()) {
                        return;
                    }
                    int refundedCount = 0;
                    BigDecimal refundedTotal = BigDecimal.ZERO;
                    int refundFailedCount = 0;
                    int cancelledPendingCount = 0;
                    for (Order order : processedOrders) {
                        switch (order.getStatus()) {
                            case "REFUNDED" -> {
                                refundedCount++;
                                refundedTotal = refundedTotal.add(order.getTotalAmount());
                            }
                            case "REFUND_FAILED" -> refundFailedCount++;
                            case "CANCELLED" -> cancelledPendingCount++;
                            default -> { /* status inesperado — não deveria acontecer, ignora na contagem */ }
                        }
                    }
                    emailService.sendEventCancellationSummaryToProducer(company.getContactEmail(), eventName,
                            refundedCount, refundedTotal, refundFailedCount, cancelledPendingCount);
                }));
    }

    private static String outcomeLabel(String status) {
        return switch (status) {
            case "REFUNDED" -> "estornado";
            case "REFUND_FAILED" -> "falha no estorno";
            case "CANCELLED" -> "cancelado, não cobrado";
            default -> status;
        };
    }

    private static String formatCurrency(BigDecimal amount) {
        return "R$ " + amount.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }
}
