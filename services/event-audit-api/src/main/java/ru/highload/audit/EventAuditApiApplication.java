package ru.highload.audit;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import ru.highload.audit.infrastructure.kafka.config.ConfigTopicProperties;

@SpringBootApplication
@EnableConfigurationProperties(ConfigTopicProperties.class)
public class EventAuditApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(EventAuditApiApplication.class, args);
    }
}
