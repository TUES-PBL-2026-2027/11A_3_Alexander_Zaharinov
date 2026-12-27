package com.clubrank;

import java.time.Clock;
import java.util.Random;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class ClubRankApplication {

    public static void main(String[] args) {
        SpringApplication.run(ClubRankApplication.class, args);
    }

    // Classes ask for the time and for chance instead of creating them,
    // so a test can hand in a fixed clock or a predictable Random.
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    Random random() {
        return new Random();
    }
}
