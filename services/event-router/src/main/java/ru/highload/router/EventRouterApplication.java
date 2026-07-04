package ru.highload.router;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import ru.highload.router.application.config.EventRouterProperties;
import ru.highload.router.infrastructure.kafka.RouterTopicProperties;

@SpringBootApplication
@EnableConfigurationProperties({
        EventRouterProperties.class,
        RouterTopicProperties.class
})
public class EventRouterApplication {

    public static void main(String[] args) {
        SpringApplication.run(EventRouterApplication.class, args);
    }
}
