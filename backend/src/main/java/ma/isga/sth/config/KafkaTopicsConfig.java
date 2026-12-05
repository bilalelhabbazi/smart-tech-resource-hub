package ma.isga.sth.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
@ConditionalOnProperty(prefix = "app.kafka", name = "enabled", havingValue = "true")
public class KafkaTopicsConfig {

    @Bean
    public NewTopic userEventsTopic(AppProperties props) {
        return TopicBuilder.name(props.kafka().eventsTopic()).partitions(3).replicas(1)
                .config("retention.ms", String.valueOf(7L * 24 * 3600 * 1000)).build();
    }

    @Bean
    public NewTopic ingestionTopic(AppProperties props) {
        return TopicBuilder.name(props.kafka().ingestionTopic()).partitions(1).replicas(1).build();
    }
}
