package com.backend.controller;

import com.backend.service.DownstreamService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

/** Compra: reenvía POST /api/ordenes al microservicio de productos con el token del usuario. */
@RestController
@RequestMapping("/api/ordenes")
public class OrdenBffController {

    private final RestClient productos;
    private final DownstreamService downstream;

    public OrdenBffController(@Qualifier("productosClient") RestClient productos, DownstreamService downstream) {
        this.productos = productos;
        this.downstream = downstream;
    }

    @PostMapping
    public ResponseEntity<String> crear(@RequestBody String body, @AuthenticationPrincipal Jwt jwt) {
        return downstream.forward(productos, HttpMethod.POST, "/api/ordenes", body, jwt);
    }
}
