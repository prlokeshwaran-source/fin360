package com.example.fin.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.rekognition.RekognitionClient;

@Configuration
public class AwsConfig {
	@Bean(destroyMethod = "close")
	RekognitionClient rekognitionClient(@Value("${app.aws.region}") String region) {
		return RekognitionClient.builder().region(Region.of(region)).build();
	}
}
