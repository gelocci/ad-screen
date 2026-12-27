package br.com.locci.adscreen;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
public class AdScreenApplication {

	public static void main(String[] args) {
		SpringApplication.run(AdScreenApplication.class, args);
	}

}
