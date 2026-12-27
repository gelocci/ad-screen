package br.com.locci.adscreen.login;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Login pelo Gelocci Auth (repo gelocci/authenticator). Ligado em produção com LOGIN_CENTRAL=true.
 * Desligado, vale a senha guardada no próprio AdScreen, para rodar na máquina sem Keycloak.
 */
@Component
public class CentralLogin {

    private final boolean enabled;
    private final String issuer;
    private final String internalUrl;
    private final String clientId;
    private final String clientSecret;
    private final Set<String> platformAdmins;

    public CentralLogin(
            @Value("${app.login.central}") boolean enabled,
            @Value("${app.login.issuer}") String issuer,
            @Value("${app.login.internal-url}") String internalUrl,
            @Value("${app.login.client-id}") String clientId,
            @Value("${app.login.client-secret}") String clientSecret,
            @Value("${app.login.platform-admins}") String platformAdmins
    ) {
        if (enabled && clientSecret.isBlank()) {
            throw new IllegalStateException("LOGIN_CENTRAL está ligado sem KEYCLOAK_CLIENT_SECRET.");
        }
        this.enabled = enabled;
        this.issuer = issuer;
        this.internalUrl = internalUrl;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.platformAdmins = Arrays.stream(platformAdmins.split(","))
                .map(e -> e.strip().toLowerCase(Locale.ROOT))
                .filter(e -> !e.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    public boolean enabled() { return enabled; }
    public String issuer() { return issuer; }
    public String clientId() { return clientId; }
    public String clientSecret() { return clientSecret; }

    public boolean isPlatformAdmin(String email) {
        return platformAdmins.contains(email);
    }

    /** Endereço que o navegador abre. */
    public String publicEndpoint(String name) {
        return issuer + "/protocol/openid-connect/" + name;
    }

    /** O mesmo endereço, por dentro da rede do servidor quando KEYCLOAK_INTERNAL_URL existe. */
    public String internalEndpoint(String name) {
        if (internalUrl.isBlank()) return publicEndpoint(name);
        String path = UriComponentsBuilder.fromUriString(issuer).build().getPath();
        return internalUrl.replaceAll("/$", "") + path + "/protocol/openid-connect/" + name;
    }

    /** Sair do AdScreen também encerra a conta gelocci neste navegador, como nos outros apps. */
    public String logoutUrl(String backTo, String idToken) {
        var url = UriComponentsBuilder.fromUriString(publicEndpoint("logout"))
                .queryParam("client_id", "{client}").queryParam("post_logout_redirect_uri", "{back}");
        if (idToken == null) {
            return url.encode().buildAndExpand(clientId, backTo).toUriString();
        }
        return url.queryParam("id_token_hint", "{token}").encode().buildAndExpand(clientId, backTo, idToken).toUriString();
    }
}
