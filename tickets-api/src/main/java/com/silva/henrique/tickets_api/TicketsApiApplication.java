package com.silva.henrique.tickets_api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class TicketsApiApplication {

	public static void main(String[] args) {
		SpringApplication.run(TicketsApiApplication.class, args);
	}

}
