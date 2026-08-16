package com.example.fineract;

import com.example.fineract.config.FineractProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(FineractProperties.class)
public class FineractIntegrationApplication {

    public static void main(String[] args) {
        SpringApplication.run(FineractIntegrationApplication.class, args);
    }
}
