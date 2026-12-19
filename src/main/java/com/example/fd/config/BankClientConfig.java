package com.example.fd.config;

import java.net.http.HttpClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class BankClientConfig {

    /**
     * RestClient used for every bank call.
     *
     * The JDK HttpClient is used on purpose: it never silently re-sends a POST, so
     * "never retry the create call" cannot be broken by the HTTP library underneath us.
     * HTTP/1.1 is forced to keep the plain-HTTP fake bank simple and predictable.
     */
    @Bean
    public RestClient bankRestClient(RestClient.Builder builder, BankProperties props) {
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(props.connectTimeout())
                .build();

        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(props.readTimeout());

        return builder
                .baseUrl(props.baseUrl())
                .requestFactory(factory)
                .build();
    }
}
