package br.com.locci.adscreen.ad.controller;

import br.com.locci.adscreen.ad.entity.AdColor;
import br.com.locci.adscreen.ad.entity.AdFigure;
import br.com.locci.adscreen.ad.entity.AdFormat;
import br.com.locci.adscreen.ad.entity.AdMotion;
import br.com.locci.adscreen.ad.entity.AdNeon;
import br.com.locci.adscreen.ad.service.AdDraft;
import br.com.locci.adscreen.screen.entity.Transition;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Os campos de admin/ads/form.html. */
public record AdForm(AdFormat format, String title, String subtitle, String badge, AdColor color, String price,
                     List<Item> items, MultipartFile image, Boolean removeImage, String oldPrice,
                     @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endsAt, String link,
                     @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate eventDate,
                     List<String> topics, Transition transition, String art, List<String> photoKeys, List<MultipartFile> photos,
                     Boolean standing, String customColor, AdFigure figure, Integer itemSeconds, MultipartFile video,
                     AdMotion.Effect effect, AdMotion.TitleEntrance titleEntrance, AdMotion.BadgeEntrance badgeEntrance,
                     Boolean cutout, AdNeon neon, String imageCredit) {

    private static final long MAX_PHOTO_BYTES = 5 * 1024 * 1024;

    public record Item(UUID id, String name, String price, String detail, String code, MultipartFile image,
                       Boolean removeImage) {
    }

    AdDraft toDraft() throws IOException {
        List<AdDraft.Item> drafts = new ArrayList<>();
        if (items != null) {
            for (Item i : items) {
                if (i != null) {
                    drafts.add(new AdDraft.Item(i.id(), i.name(), i.price(), i.detail(), i.code(), bytes(i.image()),
                            Boolean.TRUE.equals(i.removeImage())));
                }
            }
        }
        return new AdDraft(format == null ? AdFormat.TEXT : format, title, subtitle, badge, color, price, drafts,
                bytes(image), Boolean.TRUE.equals(removeImage), transition,
                new AdDraft.Details(oldPrice, endsAt, link, eventDate, topics == null ? List.of() : topics,
                        new AdDraft.Free(art, newPhotos()), itemSeconds,
                        video == null || video.isEmpty() ? null : new AdDraft.Video(video, video.getSize()),
                        new AdMotion(effect, titleEntrance, badgeEntrance, cutout), neon, imageCredit), Boolean.TRUE.equals(standing), customColor, figure);
    }

    private Map<String, byte[]> newPhotos() throws IOException {
        Map<String, byte[]> result = new HashMap<>();
        if (photoKeys != null && photos != null) {
            for (int i = 0; i < Math.min(photoKeys.size(), photos.size()); i++) {
                byte[] data = bytes(photos.get(i));
                if (data != null) {
                    result.put(photoKeys.get(i), data);
                }
            }
        }
        return result;
    }

    static byte[] bytes(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            return null;
        }
        if (file.getSize() > MAX_PHOTO_BYTES) {
            throw new IllegalArgumentException("A foto pode ter até 5 MB.");
        }
        return file.getBytes();
    }
}
