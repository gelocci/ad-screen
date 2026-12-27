package br.com.locci.adscreen.ad.controller;

import br.com.locci.adscreen.ad.entity.AdColor;
import br.com.locci.adscreen.ad.entity.AdFormat;
import br.com.locci.adscreen.ad.service.AdDraft;
import br.com.locci.adscreen.screen.entity.Transition;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Os campos de admin/ads/form.html. */
public record AdForm(AdFormat format, String title, String subtitle, String badge, AdColor color, String price,
                     List<Item> items, MultipartFile image, Boolean removeImage, String oldPrice,
                     @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endsAt, String link,
                     @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate eventDate,
                     List<String> topics, Transition transition) {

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
                new AdDraft.Details(oldPrice, endsAt, link, eventDate, topics == null ? List.of() : topics));
    }

    private static byte[] bytes(MultipartFile file) throws IOException {
        return file == null || file.isEmpty() ? null : file.getBytes();
    }
}
