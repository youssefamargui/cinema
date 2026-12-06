package fr.cineresa.films;

import fr.cineresa.contracts.kafka.KafkaReliabilityConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableKafka
@EnableScheduling
@Import(KafkaReliabilityConfiguration.class)
public class FilmsApplication {
    public static void main(String[] args) {
        SpringApplication.run(FilmsApplication.class, args);
    }
}
