package br.com.locci.adscreen.login;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestCustomizers;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;

@Configuration
@ConditionalOnBooleanProperty("app.login.central")
public class CentralLoginConfig {

    static final String REGISTRATION = "gelocci";
    private static final String START = "/oauth2/authorization";

    @Bean
    ClientRegistrationRepository clientRegistrationRepository(CentralLogin login) {
        // endereços explícitos para separar o que o navegador abre do que o servidor chama por dentro
        return new InMemoryClientRegistrationRepository(ClientRegistration.withRegistrationId(REGISTRATION)
                .clientId(login.clientId())
                .clientSecret(login.clientSecret())
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .scope("openid", "email", "profile")
                .issuerUri(login.issuer())
                .authorizationUri(login.publicEndpoint("auth"))
                .tokenUri(login.internalEndpoint("token"))
                .jwkSetUri(login.internalEndpoint("certs"))
                .userNameAttributeName("sub")
                .build());
    }

    @Bean
    OAuth2AuthorizationRequestResolver authorizationRequestResolver(ClientRegistrationRepository registrations) {
        var standard = new DefaultOAuth2AuthorizationRequestResolver(registrations, START);
        standard.setAuthorizationRequestCustomizer(OAuth2AuthorizationRequestCustomizers.withPkce());
        return new OAuth2AuthorizationRequestResolver() {
            @Override
            public OAuth2AuthorizationRequest resolve(HttpServletRequest request) {
                return adjust(request, standard.resolve(request));
            }

            @Override
            public OAuth2AuthorizationRequest resolve(HttpServletRequest request, String registrationId) {
                return adjust(request, standard.resolve(request, registrationId));
            }
        };
    }

    /** Abre direto a tela de criar conta ou de trocar a senha, ou o login com o e-mail já escrito. */
    private static OAuth2AuthorizationRequest adjust(HttpServletRequest request, OAuth2AuthorizationRequest original) {
        if (original == null) return null;
        return OAuth2AuthorizationRequest.from(original).additionalParameters(extra -> {
            if (request.getParameter("new") != null) extra.put("prompt", "create");
            if (request.getParameter("password") != null) extra.put("kc_action", "UPDATE_PASSWORD");
            String email = request.getParameter("email");
            if (email != null && !email.isBlank()) extra.put("login_hint", email);
        }).build();
    }
}
