package br.com.locci.adscreen.contact.service;

import br.com.locci.adscreen.contact.entity.ContactMessage;
import br.com.locci.adscreen.contact.entity.ContactPhoto;
import br.com.locci.adscreen.contact.repository.ContactMessageRepository;
import br.com.locci.adscreen.contact.repository.ContactPhotoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** O cliente pede e a equipe do AdScreen cria o anúncio. O pedido cai em Mensagens. */
@Service
public class AdRequestService {

    public static final int MAX_PHOTOS = 5;
    private static final int MAX_BYTES = 5 * 1024 * 1024;

    private final ContactMessageRepository messages;
    private final ContactPhotoRepository photos;

    public AdRequestService(ContactMessageRepository messages, ContactPhotoRepository photos) {
        this.messages = messages;
        this.photos = photos;
    }

    @Transactional
    public void send(String organization, String email, boolean standing, String idea, List<byte[]> files) {
        if (files.size() > MAX_PHOTOS) throw new IllegalArgumentException("Envie até " + MAX_PHOTOS + " fotos.");
        if (files.stream().anyMatch(file -> file.length > MAX_BYTES)) {
            throw new IllegalArgumentException("Cada foto pode ter até 5 MB.");
        }
        ContactMessage message = messages.save(ContactMessage.adRequest(organization, email, standing, idea));
        for (int i = 0; i < files.size(); i++) {
            photos.save(new ContactPhoto(message.getId(), i, files.get(i)));
        }
    }
}
