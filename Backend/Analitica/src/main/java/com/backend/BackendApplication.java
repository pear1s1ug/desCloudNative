package com.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Microservicio de analítica en tiempo real.
 * Consume los tópicos Kafka de ventas e inventario (grupo nexus.analitica) y mantiene
 * indicadores actualizados que se consultan por REST.
 */
@SpringBootApplication
@EnableScheduling // DltMonitor
public class BackendApplication {

	public static void main(String[] args) {
		SpringApplication.run(BackendApplication.class, args);
	}

}
