package ru.highload.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import ru.highload.gateway.application.config.DeduplicationProperties;
import ru.highload.gateway.application.config.WebhookGatewayProperties;
import ru.highload.gateway.infrastructure.kafka.config.GatewayTopicProperties;

@SpringBootApplication
@EnableConfigurationProperties({
        GatewayTopicProperties.class,
        DeduplicationProperties.class,
        WebhookGatewayProperties.class
})
public class WebhookGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(WebhookGatewayApplication.class, args);
    }
}
