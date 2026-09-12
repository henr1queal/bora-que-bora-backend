package br.com.silva.henrique.workerbookings;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class WorkerBookingsApplication {

    public static void main(String[] args) {
        SpringApplication.run(WorkerBookingsApplication.class, args);
    }

}
