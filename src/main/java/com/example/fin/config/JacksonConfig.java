package com.example.fin.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class JacksonConfig {
	@Bean
	ObjectMapper jackson2ObjectMapper() {
		return new ObjectMapper();
	}
}
