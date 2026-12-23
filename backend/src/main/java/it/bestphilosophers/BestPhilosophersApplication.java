package it.bestphilosophers;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class BestPhilosophersApplication {

    public static void main(String[] args) {
        SpringApplication.run(BestPhilosophersApplication.class, args);
    }
}
