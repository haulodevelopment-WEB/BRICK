package com.brick;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class BrickApplication {

	public static void main(String[] args) {
		SpringApplication.run(BrickApplication.class, args);
	}

}
