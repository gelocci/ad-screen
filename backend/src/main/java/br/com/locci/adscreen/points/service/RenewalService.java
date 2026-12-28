package br.com.locci.adscreen.points.service;

import br.com.locci.adscreen.common.Mailer;
import br.com.locci.adscreen.organization.address.OrganizationAddress;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.repository.OrganizationRepository;
import br.com.locci.adscreen.points.entity.PaymentCard;
import br.com.locci.adscreen.points.entity.PointPricing;
import br.com.locci.adscreen.points.entity.PointRequest;
import br.com.locci.adscreen.points.payment.PaymentGateway;
import br.com.locci.adscreen.points.repository.PaymentCardRepository;
import br.com.locci.adscreen.points.repository.PointRequestRepository;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenTerm;
import br.com.locci.adscreen.screen.repository.ScreenRepository;
import br.com.locci.adscreen.screen.repository.ScreenTermRepository;
import br.com.locci.adscreen.user.repository.OrganizationUserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** O que acontece com as TVs pagas quando a data chega. A que vence fica inativa pela própria data, sem depender daqui. */
@Service
@Transactional
public class RenewalService {

    private static final int NOTICE_DAYS = 7;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final OrganizationRepository organizationRepository;
    private final OrganizationUserRepository organizationUserRepository;
    private final ScreenRepository screenRepository;
    private final ScreenTermRepository termRepository;
    private final PaymentCardRepository cardRepository;
    private final PointRequestRepository requestRepository;
    private final PointService pointService;
    private final PaymentGateway gateway;
    private final OrganizationAddress address;
    private final Mailer mailer;

    public RenewalService(OrganizationRepository organizationRepository, OrganizationUserRepository organizationUserRepository,
                          ScreenRepository screenRepository, ScreenTermRepository termRepository, PaymentCardRepository cardRepository,
                          PointRequestRepository requestRepository, PointService pointService, OrganizationAddress address, Mailer mailer,
                          PaymentGateway gateway) {
        this.gateway = gateway;
        this.organizationRepository = organizationRepository;
        this.organizationUserRepository = organizationUserRepository;
        this.screenRepository = screenRepository;
        this.termRepository = termRepository;
        this.cardRepository = cardRepository;
        this.requestRepository = requestRepository;
        this.pointService = pointService;
        this.address = address;
        this.mailer = mailer;
    }

    /** O que é cobrado junto, em um pagamento só. */
    private record Charge(UUID cardId, int months) {
    }

    /**
     * Cobra no cartão as renovações automáticas que vencem hoje, nunca antes.
     * Se o cartão não passa, a renovação automática desliga, e a TV só volta quando alguém pagar.
     */
    public void renew(UUID organizationId) {
        Organization organization = organizationRepository.findForUpdate(organizationId).orElseThrow();
        PointPricing pricing = pointService.pricingFor(organizationId);
        LocalDate today = ScreenTerm.today();
        Map<Charge, List<ScreenTerm>> due = termRepository.findByOrganizationIdOrderByPaidUntilDesc(organizationId).stream()
                .filter(t -> t.isAutomatic() && !t.getPaidUntil().isAfter(today))
                .collect(Collectors.groupingBy(t -> new Charge(t.getRenewCardId(), t.getMonths())));
        due.forEach((charge, terms) -> {
            PaymentCard card = cardRepository.findById(charge.cardId()).orElseThrow();
            if (pricing.getMonthlyCents() == null) {
                terms.forEach(t -> t.renewWith(null));
                return;
            }
            PointRequest request = requestRepository.save(PointRequest.create(organization, terms.size(),
                    PointService.price(pricing, terms.size(), charge.months()), charge.months()));
            request.renewing(terms.size());
            request.forScreens(terms.stream().map(ScreenTerm::getScreenId).toList(), true);
            request.payingWith(card.getLabel());
            if (request.getAddedCents() == 0 || gateway.charge(card, request)) {
                request.approve();
                terms.forEach(ScreenTerm::renewAutomatically);
            } else {
                request.decline();
                terms.forEach(t -> t.renewWith(null));
            }
        });
    }

    /** A vaga paga que ficou sem TV até vencer deixa de existir. */
    public void dropEmpty(UUID organizationId) {
        Organization organization = organizationRepository.findForUpdate(organizationId).orElseThrow();
        List<ScreenTerm> expired = termRepository.findFree(organizationId).stream().filter(ScreenTerm::isExpired).toList();
        if (!expired.isEmpty()) {
            organization.changeScreenLimit(Math.max(0, organization.getScreenLimit() - expired.size()));
            termRepository.deleteAll(expired);
        }
    }

    /** Avisa os administradores, uma vez por vencimento. Quem tem renovação automática não precisa fazer nada. */
    public void warn(UUID organizationId) {
        LocalDate limit = ScreenTerm.today().plusDays(NOTICE_DAYS);
        List<ScreenTerm> ending = termRepository.findByOrganizationIdOrderByPaidUntilDesc(organizationId).reversed().stream()
                .filter(t -> t.getScreenId() != null && !t.isAutomatic() && !t.isExpired() && !t.isNotified())
                .filter(t -> !t.getPaidUntil().isAfter(limit)).toList();
        if (ending.isEmpty() || !mailer.enabled()) {
            return;
        }
        Organization organization = organizationRepository.findById(organizationId).orElseThrow();
        Map<UUID, String> names = screenRepository.findAllById(ending.stream().map(ScreenTerm::getScreenId).toList()).stream()
                .collect(Collectors.toMap(Screen::getId, Screen::getName));
        String list = ending.stream().map(t -> names.get(t.getScreenId()) + ": vence em " + t.getPaidUntil().format(DATE))
                .collect(Collectors.joining("\n"));
        String link = address.enabled() ? "\n\nPara renovar: https://" + organization.getSlug() + "." + address.domain() + "/screens" : "";
        String subject = ending.size() == 1 ? names.get(ending.getFirst().getScreenId()) + " vence em " + ending.getFirst().getPaidUntil().format(DATE)
                : ending.size() + " TVs vencem nos próximos dias";
        boolean sent = false;
        for (var person : organizationUserRepository.findByOrganizationIdFetchUser(organizationId)) {
            if (person.access().administrator()) {
                sent |= mailer.send(person.getUser().getEmail(), subject, organization.getName() + "\n\n" + list + link + "\n");
            }
        }
        if (sent) {
            ending.forEach(ScreenTerm::notified);
        }
    }
}
