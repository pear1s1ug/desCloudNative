package com.backend.controller;

import com.backend.service.DownstreamService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

/**
 * Indicadores en tiempo real del microservicio Analítica (alimentado por Kafka).
 * El BFF reenvía el token; Analítica exige el rol Admin.
 */
@RestController
@RequestMapping("/api/analitica")
public class AnaliticaBffController {

    private final RestClient analitica;
    private final DownstreamService downstream;

    public AnaliticaBffController(@Qualifier("analiticaClient") RestClient analitica, DownstreamService downstream) {
        this.analitica = analitica;
        this.downstream = downstream;
    }

    @GetMapping("/resumen")
    public ResponseEntity<String> resumen(@AuthenticationPrincipal Jwt jwt) {
        return downstream.forward(analitica, HttpMethod.GET, "/api/analitica/resumen", null, jwt);
    }
}
