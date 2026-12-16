package com.dreamzhub.ops;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class OpsHubApplication {

    public static void main(String[] args) {
        SpringApplication.run(OpsHubApplication.class, args);
    }
}
