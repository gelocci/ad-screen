package br.com.locci.adscreen.screen;

import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Os passos do pagamento de demonstração depois de "Pagar e continuar". */
final class Pagamento {

    private Pagamento() {
    }

    /** Se abriu o Pix ou a página do cartão, paga, e devolve para onde a pessoa vai depois. */
    static ResultActions conclui(MockMvc mvc, RequestPostProcessor quem, UUID organizacao, ResultActions resposta) throws Exception {
        String destino = resposta.andReturn().getResponse().getRedirectedUrl();
        if (destino == null || !destino.contains("/pay/")) {
            return resposta;
        }
        boolean cartao = destino.endsWith("/card");
        var paga = post(cartao ? destino : destino + "/simulate").with(quem).param("organizationId", organizacao.toString());
        String volta = mvc.perform(cartao ? paga.param("sample", "VISA") : paga).andReturn().getResponse().getRedirectedUrl();
        return mvc.perform(get(volta).with(quem));
    }
}
