package br.com.locci.adscreen.points.service;

import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.repository.OrganizationRepository;
import br.com.locci.adscreen.points.entity.PaymentCard;
import br.com.locci.adscreen.points.entity.PaymentCard.Sample;
import br.com.locci.adscreen.points.entity.PeriodDiscounts;
import br.com.locci.adscreen.points.entity.PointPricing;
import br.com.locci.adscreen.points.entity.PointRequest;
import br.com.locci.adscreen.points.payment.PaymentGateway;
import br.com.locci.adscreen.points.repository.PaymentCardRepository;
import br.com.locci.adscreen.points.repository.PointRequestRepository;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenTerm;
import br.com.locci.adscreen.screen.repository.ScreenTermRepository;
import br.com.locci.adscreen.screen.service.ScreenService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** Cobra e ativa as TVs cadastradas. Quem cobra é o PaymentGateway. */
@Service
@Transactional
public class CheckoutService {

    public static final String PIX = "PIX";
    public static final String NEW_CARD = "NEW_CARD";
    public static final String COMPANY_CARD = "COMPANY_CARD";

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final PaymentCardRepository cardRepository;
    private final PointRequestRepository requestRepository;
    private final OrganizationRepository organizationRepository;
    private final PointService pointService;
    private final ScreenService screenService;
    private final ScreenTermRepository termRepository;
    private final PaymentGateway gateway;

    public CheckoutService(PaymentCardRepository cardRepository, PointRequestRepository requestRepository,
                           OrganizationRepository organizationRepository, PointService pointService, ScreenService screenService,
                           ScreenTermRepository termRepository, PaymentGateway gateway) {
        this.gateway = gateway;
        this.termRepository = termRepository;
        this.cardRepository = cardRepository;
        this.requestRepository = requestRepository;
        this.organizationRepository = organizationRepository;
        this.pointService = pointService;
        this.screenService = screenService;
    }

    /** Um tempo que dá para contratar. */
    public record Period(int months, String label, String hint, String until) {
    }

    /** Os descontos são nulos quando não há. */
    public record Bill(String full, String byScreens, String byTime, String total) {
        static Bill of(PointPricing.Price price) {
            return new Bill(Money.format(price.full()), discount(price.byScreens()), discount(price.byTime()), Money.format(price.total()));
        }

        private static String discount(long cents) {
            return cents == 0 ? null : Money.format(cents);
        }
    }

    /** Um valor para cada número de meses. Fica vazio quando o preço é a combinar. */
    public record Step(Map<Integer, Bill> bills) {
    }

    /** steps.get(n) é o resultado de pagar n TVs. */
    public record Quote(int points, boolean priced, List<Period> periods, List<Step> steps) {
    }

    @Transactional(readOnly = true)
    public Quote quote(UUID organizationId, int drafts) {
        int points = organizationRepository.findById(organizationId).orElseThrow().getScreenLimit();
        PointPricing pricing = pointService.pricingFor(organizationId);
        boolean priced = pricing.getMonthlyCents() != null;
        List<Integer> options = priced ? PeriodDiscounts.PERIODS : List.of();
        return new Quote(points, priced, options.stream().map(months -> {
            int percent = pricing.getPeriods().percent(months);
            return new Period(months, PeriodDiscounts.label(months),
                    percent == 0 ? Money.format(pricing.priceFor(1, months).full()) + " por TV" : percent + "% de desconto",
                    PointService.paidUntil(months).format(DATE));
        }).toList(), IntStream.rangeClosed(0, drafts).mapToObj(n -> new Step(options.stream()
                .collect(Collectors.toMap(m -> m, m -> Bill.of(pricing.priceFor(n, m)))))).toList());
    }

    /** O que a pessoa mandou da página de pagamento. seen é o version() daquele momento. */
    public record Order(int points, String seen, Set<UUID> screens, Integer months, String payment, boolean automatic) {
    }

    /** Muda a cada renovação: um clique repetido não paga duas vezes. */
    @Transactional(readOnly = true)
    public String version(UUID organizationId) {
        return Integer.toHexString(termRepository.findByOrganizationIdOrderByPaidUntilDesc(organizationId).stream()
                .map(t -> t.getScreenId() + " " + t.getPaidUntil()).sorted().toList().hashCode());
    }

    /**
     * Começa o pagamento. O cartão salvo é cobrado na hora; o Pix e o cartão novo ficam esperando, e nada muda nas TVs
     * até caírem. Recebe os pontos que a pessoa via na página: assim ela nunca paga um valor diferente do que viu, nem
     * duas vezes. Quem não é administrador paga com o que já está cadastrado, sem mudar a forma de pagamento da
     * organização nem ligar a renovação automática.
     */
    public PointRequest order(UUID organizationId, String buyerEmail, boolean administrator, Order order) {
        Organization organization = organizationRepository.findForUpdate(organizationId).orElseThrow();
        if (order.screens().isEmpty()) {
            throw new IllegalArgumentException("Escolha pelo menos uma TV.");
        }
        List<ScreenTerm> renewed = termRepository.findByOrganizationIdAndScreenIdIn(organizationId, order.screens());
        if (organization.getScreenLimit() != order.points() || !renewed.isEmpty() && !version(organizationId).equals(order.seen())) {
            throw new IllegalArgumentException("Suas TVs mudaram enquanto esta página estava aberta. Confira o valor e confirme de novo.");
        }
        if (renewed.size() + drafts(organizationId, order.screens()).size() != order.screens().size()) {
            throw new IllegalArgumentException("Uma dessas TVs já foi ativada ou excluída. Confira a lista.");
        }
        Organization.requireValidLimit(order.points() + order.screens().size() - renewed.size()); // antes de cobrar
        PointPricing pricing = pointService.pricingFor(organizationId);
        boolean priced = pricing.getMonthlyCents() != null;
        boolean pix = PIX.equals(order.payment());
        boolean newCard = administrator && NEW_CARD.equals(order.payment());
        PaymentCard card = !priced || pix || newCard ? null : savedCard(organizationId, administrator, order.payment());
        Boolean automatic = administrator && priced ? !pix && order.automatic() : null;

        List<PointRequest> waiting = requestRepository.findWaiting(organizationId, Instant.now()).stream()
                .filter(r -> !Collections.disjoint(r.getScreens(), order.screens())).toList();
        if (pix && priced) {
            long price = PointService.price(pricing, order.screens().size(), order.months());
            Optional<PointRequest> same = waiting.stream().filter(r -> r.getPixCode() != null && r.getAddedCents() == price
                    && order.months().equals(r.getMonths()) && r.getScreens().equals(order.screens())).findFirst();
            if (same.isPresent()) {
                return same.get(); // clique repetido
            }
        }
        waiting.forEach(PointRequest::expire); // só um pagamento por vez para cada TV; os antigos também saem do limite da pessoa
        PointRequest request = pointService.order(organizationId, buyerEmail, order.points(), order.screens().size(), order.months());
        request.forScreens(order.screens(), automatic);
        if (!priced) {
            deliver(request, null);
            return request;
        }
        if (request.getAddedCents() == 0) {
            request.payingWith("Sem custo");
            deliver(request, card);
        } else if (pix) {
            request.waitForPix(gateway.pix(request));
        } else if (card != null) {
            request.payingWith(card.getLabel());
            if (gateway.charge(card, request)) {
                deliver(request, card);
            } else {
                request.decline();
            }
        }
        return request;
    }

    /** O Pix caiu. Chamado de novo, não muda nada. Vale mesmo com o código vencido: quem pagou recebe. */
    public void pay(UUID requestId) {
        PointRequest request = lock(requestId);
        if (!request.isApproved()) {
            deliver(request, null);
        }
    }

    /** O cartão novo passou, e fica salvo e em uso. */
    public void payWithNewCard(UUID requestId, Sample sample) {
        PointRequest request = lock(requestId);
        if (request.isApproved()) {
            return;
        }
        PaymentCard card = save(request.getOrganization(), sample);
        request.payingWith(card.getLabel());
        deliver(request, card);
    }

    /** O cartão novo não passou, e não fica salvo. */
    public void declineNewCard(UUID requestId, Sample sample) {
        PointRequest request = lock(requestId);
        if (request.isWaiting()) {
            request.payingWith(sample.getLabel());
            request.decline();
        }
    }

    /** Segura a organização antes de ler, para dois avisos do mesmo pagamento não entregarem em dobro. */
    private PointRequest lock(UUID requestId) {
        UUID organizationId = requestRepository.findOrganizationId(requestId).orElseThrow();
        organizationRepository.findForUpdate(organizationId).orElseThrow();
        return requestRepository.findById(requestId).orElseThrow();
    }

    /** Ativa as novas e renova as outras. A TV que saiu enquanto o Pix esperava fica como vaga paga. */
    private void deliver(PointRequest request, PaymentCard card) {
        UUID organizationId = request.getOrganization().getId();
        List<ScreenTerm> renewed = termRepository.findByOrganizationIdAndScreenIdIn(organizationId, request.getScreens());
        Set<UUID> fresh = drafts(organizationId, request.getScreens());
        pointService.deliver(request, request.getQuantity() - renewed.size(), renewed);
        if (!fresh.isEmpty()) {
            screenService.activate(organizationId, fresh, PointService.paidUntil(request.getMonths()));
        }
        if (request.getAutomatic() != null) { // pago por um administrador: a forma de pagamento passa a ser esta
            use(organizationId, card);
            UUID renewWith = request.getAutomatic() && card != null ? card.getId() : null;
            termRepository.findByOrganizationIdAndScreenIdIn(organizationId, request.getScreens()).forEach(term -> term.renewWith(renewWith));
        }
        requestRepository.findWaiting(organizationId, Instant.now()).stream()
                .filter(r -> !Collections.disjoint(r.getScreens(), request.getScreens())).forEach(PointRequest::expire);
    }

    private Set<UUID> drafts(UUID organizationId, Set<UUID> among) {
        return screenService.drafts(organizationId).stream().map(Screen::getId).filter(among::contains).collect(Collectors.toSet());
    }

    @Transactional(readOnly = true)
    public Optional<PointRequest> find(UUID organizationId, UUID requestId) {
        Optional<PointRequest> request = requestRepository.findByIdAndOrganization_Id(requestId, organizationId);
        request.ifPresent(r -> r.getScreens().size()); // a página usa depois da transação
        return request;
    }

    /** O Pix que já espera o pagamento de todas estas TVs. */
    @Transactional(readOnly = true)
    public Optional<UUID> waitingPix(UUID organizationId, Set<UUID> screens) {
        return requestRepository.findWaiting(organizationId, Instant.now()).stream()
                .filter(r -> r.getPixCode() != null && r.getScreens().containsAll(screens)).map(PointRequest::getId).findFirst();
    }

    /** Pago, por este pedido ou por outro das mesmas TVs que entrou depois: não se paga de novo. */
    @Transactional(readOnly = true)
    public boolean isSettled(PointRequest request) {
        return request.isApproved() || requestRepository.isAnyPaidSince(request.getOrganization().getId(), request.getScreens(), request.getCreatedAt());
    }

    /** Até quando as TVs valem se o pedido for pago hoje. */
    @Transactional(readOnly = true)
    public String until(PointRequest request) {
        List<ScreenTerm> renewed = termRepository.findByOrganizationIdAndScreenIdIn(request.getOrganization().getId(), request.getScreens());
        Stream<LocalDate> fresh = renewed.size() < request.getQuantity() ? Stream.of(PointService.paidUntil(request.getMonths())) : Stream.empty();
        return Stream.concat(renewed.stream().map(term -> term.renewedUntil(request.getMonths())), fresh)
                .distinct().sorted().map(date -> date.format(DATE)).collect(Collectors.joining(", "));
    }

    /** Onde a pessoa digita o cartão novo. */
    public String cardPage(PointRequest request) {
        return gateway.cardPage(request);
    }

    public boolean isDemonstration() {
        return gateway.demonstration();
    }

    /** Outro código, com o preço de hoje, para as mesmas TVs. */
    public PointRequest anotherPix(UUID organizationId, String buyerEmail, boolean administrator, UUID requestId) {
        Organization organization = organizationRepository.findForUpdate(organizationId).orElseThrow();
        PointRequest old = requestRepository.findByIdAndOrganization_Id(requestId, organizationId).orElseThrow();
        if (old.getPixCode() == null || isSettled(old)) {
            throw new IllegalArgumentException("Esse pagamento já terminou.");
        }
        return order(organizationId, buyerEmail, administrator, new Order(organization.getScreenLimit(), version(organizationId),
                Set.copyOf(old.getScreens()), old.getMonths(), PIX, false));
    }

    /** Troca a forma de pagamento. A renovação automática passa para o cartão novo; com o Pix, continua no que estava. */
    public void changePayment(UUID organizationId, String payment, Sample sample) {
        Organization organization = organizationRepository.findForUpdate(organizationId).orElseThrow();
        PaymentCard card = PIX.equals(payment) ? null : NEW_CARD.equals(payment) && sample != null && !sample.isRefused()
                ? save(organization, sample) : savedCard(organizationId, true, payment);
        use(organizationId, card);
        if (card != null) {
            automatic(organizationId).forEach(term -> term.renewWith(card.getId()));
        }
    }

    /** As TVs que renovavam neste cartão param de renovar sozinhas. */
    public void deleteCard(UUID organizationId, UUID cardId) {
        organizationRepository.findForUpdate(organizationId).orElseThrow();
        cards(organizationId).stream().filter(c -> c.getId().equals(cardId)).findFirst().ifPresent(card -> {
            automatic(organizationId).filter(term -> term.getRenewCardId().equals(cardId)).forEach(term -> term.renewWith(null));
            cardRepository.delete(card);
        });
    }

    private Stream<ScreenTerm> automatic(UUID organizationId) {
        return termRepository.findByOrganizationIdOrderByPaidUntilDesc(organizationId).stream().filter(ScreenTerm::isAutomatic);
    }

    /** Liga ou desliga a renovação automática de uma TV paga. */
    public void renewAutomatically(UUID organizationId, UUID screenId, boolean automatic) {
        organizationRepository.findForUpdate(organizationId).orElseThrow();
        ScreenTerm term = termRepository.findByOrganizationIdAndScreenIdIn(organizationId, Set.of(screenId)).stream()
                .filter(t -> !t.isExpired()).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Essa TV já venceu. Pague para ela voltar."));
        term.renewWith(!automatic ? null : companyCard(organizationId).map(PaymentCard::getId)
                .orElseThrow(() -> new IllegalArgumentException("Cadastre um cartão para a renovação automática.")));
    }

    @Transactional(readOnly = true)
    public List<PaymentCard> cards(UUID organizationId) {
        return cardRepository.findByOrganization_IdOrderByCreatedAt(organizationId);
    }

    @Transactional(readOnly = true)
    public boolean isPixInUse(UUID organizationId) {
        return cards(organizationId).stream().noneMatch(PaymentCard::isInUse);
    }

    /** Os cartões de teste que o estabelecimento ainda não salvou. */
    @Transactional(readOnly = true)
    public List<Sample> samples(UUID organizationId) {
        List<String> saved = cards(organizationId).stream().map(PaymentCard::getLabel).toList();
        return Arrays.stream(Sample.values()).filter(s -> !s.isRefused() && !saved.contains(s.getLabel())).toList();
    }

    @Transactional(readOnly = true)
    public List<PointRequest> payments(UUID organizationId) {
        return requestRepository.findPayments(organizationId, Instant.now());
    }

    /** O cartão que a organização usa, ou o primeiro que ela salvou. */
    @Transactional(readOnly = true)
    public Optional<PaymentCard> companyCard(UUID organizationId) {
        List<PaymentCard> cards = cards(organizationId);
        return cards.stream().filter(PaymentCard::isInUse).findFirst().or(() -> cards.stream().findFirst());
    }

    /** Quem não é administrador usa o cartão da empresa sem saber qual é. */
    private PaymentCard savedCard(UUID organizationId, boolean administrator, String payment) {
        return (administrator ? cards(organizationId).stream().filter(c -> c.getId().toString().equals(payment)).findFirst()
                : companyCard(organizationId).filter(c -> COMPANY_CARD.equals(payment)))
                .orElseThrow(() -> new IllegalArgumentException("Escolha como pagar."));
    }

    private PaymentCard save(Organization organization, Sample sample) {
        return cards(organization.getId()).stream().filter(c -> c.getLabel().equals(sample.getLabel())).findFirst()
                .orElseGet(() -> cardRepository.save(PaymentCard.of(organization, sample)));
    }

    /** O cartão que passa a ser o da organização. Nulo é o Pix. */
    private void use(UUID organizationId, PaymentCard card) {
        cards(organizationId).forEach(c -> c.use(false));
        if (card != null) {
            card.use(true);
        }
    }
}
