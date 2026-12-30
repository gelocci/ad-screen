package br.com.locci.adscreen.ad.service;

import br.com.locci.adscreen.ad.entity.*;
import br.com.locci.adscreen.ad.repository.*;
import br.com.locci.adscreen.common.PhotoType;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.points.service.Money;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.repository.ScreenRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.*;

/** Regras dos anúncios. Quem pode fazer o quê é conferido nos controllers. */
@Service
@Transactional
public class AdService {

    private static final long MAX_VIDEO_BYTES = 40 * 1024 * 1024;

    private static final String INTERNAL = "Este formato mostra dados da empresa e só passa nas TVs dela.";

    private final AdRepository adRepository;
    private final AdImageRepository imageRepository;
    private final AdItemImageRepository itemImageRepository;
    private final AdArtPhotoRepository artPhotoRepository;
    private final AdVideoRepository videoRepository;
    private final AdPlacementRepository placementRepository;
    private final ScreenRepository screenRepository;

    public AdService(
            AdRepository adRepository,
            AdImageRepository imageRepository,
            AdItemImageRepository itemImageRepository,
            AdArtPhotoRepository artPhotoRepository,
            AdVideoRepository videoRepository,
            AdPlacementRepository placementRepository,
            ScreenRepository screenRepository
    ) {
        this.adRepository = adRepository;
        this.imageRepository = imageRepository;
        this.itemImageRepository = itemImageRepository;
        this.artPhotoRepository = artPhotoRepository;
        this.videoRepository = videoRepository;
        this.placementRepository = placementRepository;
        this.screenRepository = screenRepository;
    }

    public Ad create(Organization organization, AdDraft draft) {
        return fill(Ad.create(organization), draft);
    }

    /** Cria e já coloca nas TVs escolhidas. Se uma delas não puder receber, nada é criado. */
    public Ad create(Organization organization, AdDraft draft, List<UUID> screenIds, int seconds) {
        Ad ad = create(organization, draft);
        screenIds.forEach(screenId -> place(ad.getId(), screenId, seconds));
        return ad;
    }

    /** Alterar o anúncio devolve para aprovação os que estão em TVs de outras organizações. */
    public void update(UUID id, AdDraft draft) {
        List<AdPlacement> placements = placementRepository.findByAd_IdOrderByCreatedAt(id);
        if (fill(findAd(id), draft).isInternal() && placements.stream().anyMatch(AdPlacement::isThirdParty)) {
            throw new IllegalArgumentException(INTERNAL + " Retire o anúncio das TVs de outros locais antes.");
        }
        placements.forEach(AdPlacement::contentChanged);
    }

    private Ad fill(Ad target, AdDraft draft) {
        boolean priced = draft.format() == AdFormat.PRICE || draft.format() == AdFormat.FLASH || draft.format() == AdFormat.MOTION
                || draft.format() == AdFormat.STAGE;
        if (draft.format() != null && draft.format().isPremium() && !target.getOrganization().isPremiumAds()) {
            throw new IllegalArgumentException("Os anúncios premium são um serviço à parte. Fale conosco para contratar.");
        }
        target.update(draft.format(), draft.title(), draft.subtitle(), draft.badge(), draft.color(),
                priced ? Money.parse(draft.price()) : null);
        target.changeTransition(draft.transition());
        target.changeStanding(draft.standing());
        target.changeLook(draft.customColor(), draft.figure());
        AdArt free = null;
        switch (draft.format()) {
            case FLASH -> target.updateFlash(Money.parse(draft.details().oldPrice()), draft.details().endsAt());
            case QR -> target.updateLink(draft.details().link());
            case NOTICE -> target.updateEventDate(draft.details().eventDate());
            case NEWS -> target.updateTopics(draft.details().topics());
            case MENU -> target.updateItemSeconds(draft.details().itemSeconds());
            case STAGE -> target.updateOldPrice(Money.parse(draft.details().oldPrice()));
            case FIREWORKS -> target.updateCountdown(draft.details().endsAt());
            case NEON -> target.updateNeon(draft.details().neon());
            case MOTION -> target.updateMotion(draft.details().motion());
            case FREE -> {
                target.updateEnd(draft.details().endsAt());
                free = AdArtConverter.read(draft.details().free() == null ? null : draft.details().free().art()).checked();
                if (free.shows(AdArt.What.TRAFFIC) && !target.getOrganization().isRoadTraffic()) {
                    throw new IllegalArgumentException("O trânsito é um serviço à parte. Fale conosco para contratar.");
                }
                if (free.shows(AdArt.What.REVIEWS) && !target.getOrganization().isGoogleReviews()) {
                    throw new IllegalArgumentException("As avaliações do Google são um serviço à parte. Fale conosco para contratar.");
                }
            }
            default -> { }
        }
        if (draft.format() == AdFormat.IMAGE || draft.format().isPremium()) {
            target.updateOptionalLink(draft.details().link());
        }
        List<AdDraft.Item> typedItems = fillItems(target, draft);
        // anúncio novo: o save devolve outra instância, que é a que o banco acompanha
        Ad ad = adRepository.saveAndFlush(target);

        if (draft.image() != null) {
            imageRepository.save(new AdImage(ad.getId(), PhotoType.detect(draft.image()), draft.image()));
            ad.changeImage(draft.details().imageCredit());
        } else if (draft.removeImage() && ad.getImageVersion() != null) {
            imageRepository.deleteById(ad.getId());
            ad.removeImage();
        }
        updateVideo(ad, draft, draft.format() == AdFormat.IMAGE || free != null && free.hasVideo());
        for (AdItem item : ad.getItems()) {
            AdDraft.Item typed = typedItems.get(item.getPosition());
            if (typed.image() != null) {
                itemImageRepository.save(new AdItemImage(item.getId(), PhotoType.detect(typed.image()), typed.image()));
                item.changeImage();
            } else if (typed.removeImage() && item.getImageVersion() != null) {
                itemImageRepository.deleteById(item.getId());
                item.removeImage();
            }
        }
        updateArt(ad, free, draft.details().free());
        ad.requireContent();
        return ad;
    }

    /**
     * O anúncio em tela cheia tem uma imagem ou um vídeo: o que chega por último fica no lugar do outro.
     * O formato livre tem um vídeo quando há uma peça para ele.
     */
    private void updateVideo(Ad ad, AdDraft draft, boolean fits) {
        AdDraft.Video video = fits ? draft.details().video() : null;
        if (video != null) {
            if (video.size() > MAX_VIDEO_BYTES) {
                throw new IllegalArgumentException("O vídeo pode ter até 40 MB.");
            }
            try (InputStream index = video.source().getInputStream(); InputStream data = video.source().getInputStream()) {
                ad.changeVideo(Mp4.seconds(index));
                videoRepository.save(ad.getId(), data, video.size());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            if (ad.getImageVersion() != null) {
                imageRepository.deleteById(ad.getId());
                ad.removeImage();
            }
        } else if (ad.getVideoVersion() != null && (draft.image() != null || !fits)) {
            videoRepository.delete(ad.getId());
            ad.removeVideo();
        }
    }

    /** Guarda as fotos novas e apaga as que saíram do desenho. */
    private void updateArt(Ad ad, AdArt art, AdDraft.Free typed) {
        Map<String, UUID> photos = new HashMap<>();
        List<UUID> saved = artPhotoRepository.idsOf(ad.getId());
        saved.forEach(id -> photos.put(id.toString(), id));
        Set<String> used = art == null ? Set.of() : art.photos();
        if (art != null) {
            typed.photos().forEach((key, data) -> {
                if (used.contains(key)) {
                    photos.put(key, artPhotoRepository.save(new AdArtPhoto(ad.getId(), PhotoType.detect(data), data)).getId());
                }
            });
            ad.updateArt(art.withPhotos(photos));
        }
        List<UUID> unused = saved.stream().filter(id -> !used.contains(id.toString())).toList();
        if (!unused.isEmpty()) {
            artPhotoRepository.deleteAllOf(unused);
        }
    }

    /**
     * Linhas em branco são ignoradas, e o formato que não usa produtos fica sem nenhum.
     * Devolve o que foi digitado, na posição de cada produto.
     */
    private static List<AdDraft.Item> fillItems(Ad ad, AdDraft draft) {
        List<AdDraft.Item> typedItems = draft.format().getMaxItems() == 0 ? List.of()
                : draft.items().stream().filter(typed -> !typed.isBlank()).toList();
        if (typedItems.size() > draft.format().getMaxItems()) {
            throw new IllegalArgumentException("Este formato leva até " + draft.format().getMaxItems() + " produtos.");
        }
        Set<AdItem> kept = new HashSet<>();
        for (AdDraft.Item typed : typedItems) {
            kept.add(ad.putItem(typed.id(), kept.size(), typed.name(), Money.parse(typed.price()),
                    typed.detail(), typed.code()));
        }
        ad.keepOnly(kept);
        return typedItems;
    }

    public void delete(UUID id) {
        placementRepository.deleteAll(placementRepository.findByAd_IdOrderByCreatedAt(id));
        if (imageRepository.existsById(id)) {
            imageRepository.deleteById(id);
        }
        adRepository.deleteById(id);
    }

    public AdPlacement place(UUID adId, UUID screenId, int seconds) {
        Ad ad = findAd(adId);
        Screen screen = screenRepository.findById(screenId)
                .orElseThrow(() -> new NoSuchElementException("TV não encontrada."));
        if (placementRepository.existsByAd_IdAndScreen_Id(adId, screenId)) {
            throw new IllegalArgumentException("Este anúncio já está nessa TV.");
        }
        if (screen.isFollower()) {
            throw new IllegalArgumentException("Essa TV está em um painel. Coloque o anúncio no painel.");
        }
        if (ad.isStanding() != screen.isStanding()) {
            throw new IllegalArgumentException(ad.isStanding() ? "Este anúncio é para TV em pé, e essa está deitada."
                    : "Este anúncio é para TV deitada, e essa está em pé.");
        }
        AdPlacement placement = AdPlacement.create(ad, screen, seconds, placementRepository.lastPosition(screenId) + 1);
        if (placement.isThirdParty() && ad.isInternal()) {
            throw new IllegalArgumentException(INTERNAL);
        }
        if (placement.isThirdParty() && !screen.isOpenToThirdParty()) {
            throw new IllegalArgumentException("Essa TV não aceita anúncios de fora.");
        }
        return placementRepository.save(placement);
    }

    public void approve(UUID placementId) { findPlacement(placementId).approve(); }
    public void reject(UUID placementId) { findPlacement(placementId).reject(); }
    public void toggle(UUID placementId) { findPlacement(placementId).toggle(); }
    public void changeDuration(UUID placementId, int seconds) { findPlacement(placementId).changeDuration(seconds); }
    public void removePlacement(UUID placementId) { placementRepository.delete(findPlacement(placementId)); }

    public void moveUp(UUID placementId) {
        AdPlacement placement = findPlacement(placementId);
        List<AdPlacement> playlist = playlistForManagement(placement.getScreen().getId());
        int index = playlist.indexOf(placement);
        if (index > 0) {
            AdPlacement above = playlist.get(index - 1);
            int position = above.getPosition();
            above.moveTo(placement.getPosition());
            placement.moveTo(position);
        }
    }

    @Transactional(readOnly = true)
    public Ad findAd(UUID id) {
        return adRepository.findById(id).orElseThrow(() -> new NoSuchElementException("Anúncio não encontrado."));
    }

    @Transactional(readOnly = true)
    public AdPlacement findPlacement(UUID id) {
        return placementRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Anúncio não encontrado nessa TV."));
    }

    @Transactional(readOnly = true)
    public Optional<AdImage> findImage(UUID adId) {
        return imageRepository.findById(adId);
    }

    @Transactional(readOnly = true)
    public Optional<AdArtPhoto> findArtPhoto(UUID adId, UUID photoId) {
        return artPhotoRepository.findByIdAndAdId(photoId, adId);
    }

    /** O produto precisa ser do anúncio, porque a permissão é conferida pelo anúncio. */
    @Transactional(readOnly = true)
    public Optional<AdItemImage> findItemImage(UUID adId, UUID itemId) {
        return findAd(adId).getItems().stream().anyMatch(i -> i.getId().equals(itemId))
                ? itemImageRepository.findById(itemId) : Optional.empty();
    }

    @Transactional(readOnly = true)
    public List<Ad> findAll() {
        return adRepository.findAllByOrderByCreatedAtDesc();
    }

    @Transactional(readOnly = true)
    public List<Ad> findByOrganization(UUID organizationId) {
        return adRepository.findByOrganization_IdOrderByCreatedAtDesc(organizationId);
    }

    @Transactional(readOnly = true)
    public boolean has(UUID organizationId, AdFormat format) {
        return adRepository.existsByOrganization_IdAndFormat(organizationId, format);
    }

    @Transactional(readOnly = true)
    public Map<UUID, List<AdPlacement>> placementsByAd(List<Ad> ads) {
        Map<UUID, List<AdPlacement>> result = new HashMap<>();
        ads.forEach(ad -> result.put(ad.getId(), new ArrayList<>()));
        placementRepository.findByAd_IdIn(result.keySet())
                .forEach(p -> result.get(p.getAd().getId()).add(p));
        return result;
    }

    @Transactional(readOnly = true)
    public List<AdPlacement> placementsOf(UUID adId) {
        return placementRepository.findByAd_IdOrderByCreatedAt(adId);
    }

    @Transactional(readOnly = true)
    public List<AdPlacement> pendingFor(UUID organizationId) {
        return placementRepository.findByScreen_Organization_IdAndStatusOrderByCreatedAt(
                organizationId, PlacementStatus.PENDING);
    }

    @Transactional(readOnly = true)
    public List<AdPlacement> playlistForManagement(UUID screenId) {
        return placementRepository.findByScreen_IdAndStatusOrderByPosition(screenId, PlacementStatus.APPROVED);
    }

    /** O que a TV passa: aprovado e ligado. */
    @Transactional(readOnly = true)
    public List<AdPlacement> playlist(UUID screenId) {
        return playlistForManagement(screenId).stream().filter(AdPlacement::isEnabled).toList();
    }

    /** TVs dos próprios clientes em que um anúncio novo pode entrar. No painel, só a que manda na programação. */
    @Transactional(readOnly = true)
    public List<Screen> screensOf(List<Organization> organizations) {
        Set<UUID> ids = new HashSet<>();
        organizations.forEach(o -> ids.add(o.getId()));
        return screenRepository.findAllActive().stream()
                .filter(s -> ids.contains(s.getOrganization().getId()) && !s.isFollower())
                .toList();
    }

    /** TVs do próprio estabelecimento onde o anúncio ainda não está, na posição dele. */
    @Transactional(readOnly = true)
    public List<Screen> screensAvailableFor(Ad ad) {
        Set<UUID> used = new HashSet<>();
        placementsOf(ad.getId()).forEach(p -> used.add(p.getScreen().getId()));
        return screenRepository.findAvailableFor(ad.getOrganization().getId()).stream()
                .filter(s -> !used.contains(s.getId()) && !s.isFollower() && s.isStanding() == ad.isStanding())
                .filter(s -> !ad.isInternal() || s.getOrganization().getId().equals(ad.getOrganization().getId()))
                .toList();
    }
}
