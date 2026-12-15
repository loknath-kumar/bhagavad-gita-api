package com.loknathkumar.bhagavadgita.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class BhagavadGitaApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(BhagavadGitaApiApplication.class, args);
    }
}
