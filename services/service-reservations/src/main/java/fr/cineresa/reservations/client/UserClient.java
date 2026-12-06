package fr.cineresa.reservations.client;

import fr.cineresa.reservations.api.ReservationDtos;
import fr.cineresa.feignconfig.ReadOnlyFeignConfiguration;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "service-utilisateurs", configuration = ReadOnlyFeignConfiguration.class)
public interface UserClient {
    @GetMapping("/users/{id}")
    ReservationDtos.UserInfo getUser(@PathVariable("id") Long id);
}
