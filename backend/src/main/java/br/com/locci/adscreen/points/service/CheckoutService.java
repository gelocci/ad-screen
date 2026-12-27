package br.com.locci.adscreen.points.service;

import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.repository.OrganizationRepository;
import br.com.locci.adscreen.points.entity.PaymentCard;
import br.com.locci.adscreen.points.entity.PaymentCard.Sample;
import br.com.locci.adscreen.points.entity.PeriodDiscounts;
import br.com.locci.adscreen.points.entity.PointPricing;
import br.com.locci.adscreen.points.entity.PointRequest;
import br.com.locci.adscreen.points.repository.PaymentCardRepository;
import br.com.locci.adscreen.points.repository.PointRequestRepository;
import br.com.locci.adscreen.screen.service.ScreenService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** Paga e ativa as TVs cadastradas. O pagamento é de demonstração: a pessoa escolhe como pagar, e nada é cobrado. */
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

    public CheckoutService(PaymentCardRepository cardRepository, PointRequestRepository requestRepository,
                           OrganizationRepository organizationRepository, PointService pointService, ScreenService screenService) {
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

    /**
     * Paga e ativa, tudo ou nada. Recebe os pontos que a pessoa via na página:
     * assim ela nunca paga um valor diferente do que viu, nem duas vezes. Quem não é administrador paga com o
     * que já está cadastrado, sem mudar a forma de pagamento da organização.
     */
    public void activate(UUID organizationId, String buyerEmail, boolean administrator, int seenPoints, Set<UUID> screenIds, Integer months, String payment, Sample sample) {
        Organization organization = organizationRepository.findForUpdate(organizationId).orElseThrow();
        if (screenIds.isEmpty()) {
            throw new IllegalArgumentException("Escolha pelo menos uma TV.");
        }
        if (organization.getScreenLimit() != seenPoints) {
            throw new IllegalArgumentException("Suas TVs mudaram enquanto esta página estava aberta. Confira o valor e confirme de novo.");
        }
        PointPricing pricing = pointService.pricingFor(organizationId);
        PointRequest request = pointService.contract(organizationId, buyerEmail, seenPoints, screenIds.size(), months);
        if (pricing.getMonthlyCents() != null) {
            request.paid(administrator ? choose(organization, payment, sample) : companyPayment(organizationId, payment));
        }
        screenService.activate(organizationId, screenIds, request.getMonths() == null ? null : PointService.paidUntil(months));
    }

    /** Troca a forma de pagamento. */
    public void changePayment(UUID organizationId, String payment, Sample sample) {
        choose(organizationRepository.findForUpdate(organizationId).orElseThrow(), payment, sample);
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
        return Arrays.stream(Sample.values()).filter(s -> !saved.contains(s.getLabel())).toList();
    }

    @Transactional(readOnly = true)
    public List<PointRequest> payments(UUID organizationId) {
        return requestRepository.findTop12ByOrganization_IdAndPaidWithIsNotNullOrderByCreatedAtDesc(organizationId);
    }

    /** O cartão que a organização usa, ou o primeiro que ela salvou. */
    @Transactional(readOnly = true)
    public Optional<PaymentCard> companyCard(UUID organizationId) {
        List<PaymentCard> cards = cards(organizationId);
        return cards.stream().filter(PaymentCard::isInUse).findFirst().or(() -> cards.stream().findFirst());
    }

    private String companyPayment(UUID organizationId, String payment) {
        return PIX.equals(payment) ? "Pix" : companyCard(organizationId).filter(c -> COMPANY_CARD.equals(payment))
                .orElseThrow(() -> new IllegalArgumentException("Escolha como pagar.")).getLabel();
    }

    /** payment é PIX, NEW_CARD ou o id de um cartão salvo. O escolhido passa a ser o que está em uso. */
    private String choose(Organization organization, String payment, Sample sample) {
        List<PaymentCard> cards = cards(organization.getId());
        PaymentCard chosen = null;
        if (NEW_CARD.equals(payment) && sample != null) {
            chosen = cards.stream().filter(c -> c.getLabel().equals(sample.getLabel())).findFirst()
                    .orElseGet(() -> cardRepository.save(PaymentCard.of(organization, sample)));
        } else if (!PIX.equals(payment)) {
            chosen = cards.stream().filter(c -> c.getId().toString().equals(payment)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Escolha como pagar."));
        }
        cards.forEach(c -> c.use(false));
        if (chosen == null) {
            return "Pix";
        }
        chosen.use(true);
        return chosen.getLabel();
    }
}
