package ma.isga.sth.config;

import org.springframework.boot.web.client.ClientHttpRequestFactories;
import org.springframework.boot.web.client.ClientHttpRequestFactorySettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Configuration
public class HttpClientsConfig {

    /** Client du microservice ML (FastAPI) — timeout court : le backend bascule sur un repli si besoin. */
    @Bean
    public RestClient mlRestClient(AppProperties props) {
        var settings = ClientHttpRequestFactorySettings.DEFAULTS
                .withConnectTimeout(Duration.ofMillis(props.ml().timeoutMs()))
                .withReadTimeout(Duration.ofMillis(props.ml().timeoutMs() * 4L));
        return RestClient.builder()
                .baseUrl(props.ml().url())
                .requestFactory(ClientHttpRequestFactories.get(settings))
                .defaultHeader("X-Internal-Token", props.ml().internalToken())
                .build();
    }

    /**
     * Client dédié à l'entraînement : évaluation + entraînement + journalisation MLflow de plusieurs modèles
     * peuvent prendre plusieurs minutes (le client d'inférence, lui, garde un timeout court).
     */
    @Bean
    public RestClient mlTrainingRestClient(AppProperties props) {
        var settings = ClientHttpRequestFactorySettings.DEFAULTS
                .withConnectTimeout(Duration.ofSeconds(5))
                .withReadTimeout(Duration.ofMinutes(15));
        return RestClient.builder()
                .baseUrl(props.ml().url())
                .requestFactory(ClientHttpRequestFactories.get(settings))
                .defaultHeader("X-Internal-Token", props.ml().internalToken())
                .build();
    }

    /** Client générique pour les connecteurs externes (API officielles). */
    @Bean
    public RestClient externalRestClient() {
        var settings = ClientHttpRequestFactorySettings.DEFAULTS
                .withConnectTimeout(Duration.ofSeconds(5))
                .withReadTimeout(Duration.ofSeconds(15));
        return RestClient.builder()
                .requestFactory(ClientHttpRequestFactories.get(settings))
                .defaultHeader("User-Agent", "SmartTechResourceHub/1.0 (academic project)")
                .build();
    }
}
