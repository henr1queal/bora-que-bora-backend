package br.com.silva.henrique.workerbookings.payment.asaas;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;

/**
 * A Asaas exige um "city" (código IBGE do município) em customerData pra validar o checkout — sem
 * ele, rejeita o postalCode como inválido mesmo quando o CEP em si está correto. O comprador não
 * digita cidade/UF em lugar nenhum, então resolvemos o código IBGE a partir do CEP já informado via
 * ViaCEP (serviço público, sem necessidade de chave/token).
 */
@Component
public class ViaCepClient {

    private final RestClient restClient;

    public ViaCepClient(@Value("${viacep.base-url}") String baseUrl) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
    }

    public int resolveIbgeCity(String postalCode) {
        String digitsOnly = postalCode.replaceAll("\\D", "");
        ViaCepResponse response;
        try {
            response = restClient.get()
                    .uri("/ws/{cep}/json/", digitsOnly)
                    .retrieve()
                    .body(ViaCepResponse.class);
        } catch (RestClientException ex) {
            throw new ResponseStatusException(BAD_GATEWAY, "Falha ao consultar o CEP informado.", ex);
        }
        if (response == null || "true".equals(response.erro()) || response.ibge() == null) {
            throw new ResponseStatusException(BAD_REQUEST, "CEP inválido: " + postalCode);
        }
        return Integer.parseInt(response.ibge());
    }

    // ViaCEP só manda "erro" (como string "true") quando o CEP não existe — num CEP válido o campo
    // nem aparece na resposta, por isso precisa ser opcional/nulo aqui.
    private record ViaCepResponse(String ibge, String erro) {
    }
}
