package ec.edu.uce.crowdflow.venue.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.time.Clock;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
@EnableJpaRepositories(basePackages = "ec.edu.uce.crowdflow.venue.adapter.out", considerNestedRepositories = true)
class AppConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /** Created on startup if missing (local and QA). In Prod the topic is managed by the platform. */
    @Bean
    NewTopic venueChangedTopic(@Value("${crowdflow.topics.venue-changed}") String name) {
        return TopicBuilder.name(name).partitions(3).replicas(1).build();
    }

    @Bean
    OpenAPI openApi() {
        return new OpenAPI()
                .info(new Info().title("CrowdFlow venue service").version("0.1.0")
                        .description("Venues, zones and exits. Changes are published on the venue.changed topic"))
                .components(new Components().addSecuritySchemes("bearer",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearer"));
    }
}
