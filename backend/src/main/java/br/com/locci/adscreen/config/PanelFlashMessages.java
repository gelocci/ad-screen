package br.com.locci.adscreen.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.FlashMap;
import org.springframework.web.servlet.support.SessionFlashMapManager;

import java.util.List;

/**
 * Os avisos de "salvo" e de erro ficam guardados para o endereço do redirecionamento, que os controllers escrevem
 * com /admin. Em /platform o PanelAddressFilter troca esse endereço, e sem isto o aviso se perdia.
 */
@Component("flashMapManager")
public class PanelFlashMessages extends SessionFlashMapManager {

    @Override
    protected void updateFlashMaps(List<FlashMap> messages, HttpServletRequest request, HttpServletResponse response) {
        if (request.getRequestURI().startsWith("/platform/")) {
            for (FlashMap message : messages) {
                if (message.getTargetRequestPath() != null) {
                    message.setTargetRequestPath(PanelAddressFilter.toPlatform(message.getTargetRequestPath()));
                }
            }
        }
        super.updateFlashMaps(messages, request, response);
    }
}
