package fr.cineresa.feignconfig;

import feign.Retryer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class ReadOnlyFeignConfiguration {
    @Bean
    Retryer readOnlyRetryer() {
        return new Retryer.Default(200, 1000, 3);
    }
}
