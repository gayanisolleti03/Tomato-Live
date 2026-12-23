package com.tomato.tomato_live;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@org.springframework.scheduling.annotation.EnableScheduling
public class TomatoLiveApplication {

	public static void main(String[] args) {
		SpringApplication.run(TomatoLiveApplication.class, args);
	}

}
