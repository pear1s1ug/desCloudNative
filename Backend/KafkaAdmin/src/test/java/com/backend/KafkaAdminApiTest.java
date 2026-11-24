package com.backend;

import org.apache.kafka.clients.consumer.Consumer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Duration;
import java.util.List;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * API de administración contra un broker Kafka embebido.
 * Con un solo broker los tópicos del sistema se declaran con 1 réplica (application-test.properties);
 * el comportamiento con 3 brokers se verifica contra el clúster de infra/kafka.
 */
@SpringBootTest(properties = "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}")
@org.springframework.test.context.ActiveProfiles("test")
@AutoConfigureMockMvc
@EmbeddedKafka(count = 1)
class KafkaAdminApiTest {

    private static final String BASE = "/api/admin/kafka";
    private static final SimpleGrantedAuthority ADMIN = new SimpleGrantedAuthority("ROLE_Admin");

    @Autowired private MockMvc mvc;
    @Autowired private EmbeddedKafkaBroker broker;
    @Autowired private org.springframework.kafka.core.KafkaAdmin kafkaAdmin;

    /** El clúster embebido de 3 brokers tarda en estabilizarse cuando la máquina está cargada. */
    @org.junit.jupiter.api.BeforeEach
    void esperarClusterListo() {
        org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(60)).pollInterval(Duration.ofSeconds(1))
                .until(() -> {
                    boolean listo = mvc.perform(admin(get(BASE + "/topicos/nexus.ventas.eventos.DLT")))
                            .andReturn().getResponse().getStatus() == 200;
                    if (!listo) {
                        kafkaAdmin.initialize(); // reintenta crear los tópicos del sistema
                    }
                    return listo;
                });
    }

    private MockHttpServletRequestBuilder admin(MockHttpServletRequestBuilder req) {
        return req.with(jwt().authorities(ADMIN)).contentType(MediaType.APPLICATION_JSON);
    }

    @Test
    void sinToken_401_yCliente_403() throws Exception {
        mvc.perform(get(BASE + "/topicos")).andExpect(status().isUnauthorized());
        mvc.perform(get(BASE + "/topicos").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_Cliente"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void cluster_muestraBrokersYControlador() throws Exception {
        mvc.perform(admin(get(BASE + "/cluster")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.brokers.length()").value(1))
                .andExpect(jsonPath("$.brokers[0].controlador").value(true));
    }

    @Test
    void topicosDelSistema_seCreanConSusParametros() throws Exception {
        mvc.perform(admin(get(BASE + "/topicos/nexus.ventas.eventos")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.particiones").value(3))
                .andExpect(jsonPath("$.configuraciones['retention.ms']").value("604800000"))
                .andExpect(jsonPath("$.configuraciones['cleanup.policy']").value("delete"));
        mvc.perform(admin(get(BASE + "/topicos/nexus.inventario.eventos")))
                .andExpect(jsonPath("$.configuraciones['cleanup.policy']").value("compact"));
    }

    @Test
    void cicloCompletoDeUnTopico() throws Exception {
        mvc.perform(admin(post(BASE + "/topicos")).content("""
                {"nombre":"nexus.prueba.ciclo","particiones":3,"replicas":1,
                 "configuraciones":{"retention.ms":"3600000"}}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.detalle.length()").value(3))
                .andExpect(jsonPath("$.detalle[0].isr.length()").value(1));

        mvc.perform(admin(post(BASE + "/topicos")).content("{\"nombre\":\"nexus.prueba.ciclo\",\"replicas\":1}"))
                .andExpect(status().isConflict());

        mvc.perform(admin(patch(BASE + "/topicos/nexus.prueba.ciclo/configuraciones")).content("""
                {"configuraciones":{"retention.ms":"86400000","cleanup.policy":"compact,delete"}}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configuraciones['retention.ms']").value("86400000"))
                .andExpect(jsonPath("$.configuraciones['cleanup.policy']").value("compact,delete"));

        mvc.perform(admin(delete(BASE + "/topicos/nexus.prueba.ciclo/configuraciones/retention.ms")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configuraciones['retention.ms']").doesNotExist());

        mvc.perform(admin(post(BASE + "/topicos/nexus.prueba.ciclo/particiones")).content("{\"total\":6}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.particiones").value(6));

        mvc.perform(admin(post(BASE + "/topicos/nexus.prueba.ciclo/particiones")).content("{\"total\":4}"))
                .andExpect(status().isBadRequest());

        mvc.perform(admin(delete(BASE + "/topicos/nexus.prueba.ciclo"))).andExpect(status().isNoContent());
        mvc.perform(admin(get(BASE + "/topicos/nexus.prueba.ciclo"))).andExpect(status().isNotFound());
    }

    @Test
    void validaciones_400() throws Exception {
        mvc.perform(admin(post(BASE + "/topicos")).content("{\"nombre\":\"\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(admin(post(BASE + "/topicos")).content("{\"nombre\":\"Nexus Malo\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(admin(post(BASE + "/topicos")).content("{\"nombre\":\"nexus.x\",\"replicas\":5}"))
                .andExpect(status().isBadRequest());
        mvc.perform(admin(post(BASE + "/topicos")).content("""
                {"nombre":"nexus.x","configuraciones":{"cleanup.policy":"borrar"}}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.containsString("cleanup.policy")));
        mvc.perform(admin(post(BASE + "/topicos")).content("""
                {"nombre":"nexus.x","replicas":1,"configuraciones":{"min.insync.replicas":"2"}}"""))
                .andExpect(status().isBadRequest());
        mvc.perform(admin(post(BASE + "/topicos")).content("""
                {"nombre":"nexus.x","configuraciones":{"log.dirs":"/tmp"}}"""))
                .andExpect(status().isBadRequest());
    }

    @Test
    void topicoDelSistema_noSeBorra_409() throws Exception {
        mvc.perform(admin(delete(BASE + "/topicos/nexus.ventas.eventos"))).andExpect(status().isConflict());
        mvc.perform(admin(delete(BASE + "/topicos/no.existe"))).andExpect(status().isNotFound());
    }

    @Test
    void grupos_listarDetalleYReposicionarOffsets() throws Exception {
        // Un consumidor confirma offsets y se cierra: el grupo queda EMPTY
        var props = KafkaTestUtils.consumerProps(broker, "nexus.prueba.grupo", false);
        try (Consumer<String, String> c = new DefaultKafkaConsumerFactory<String, String>(props).createConsumer()) {
            c.subscribe(List.of("nexus.ventas.eventos"));
            c.poll(Duration.ofSeconds(3));
            c.commitSync();
        }
        org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                mvc.perform(admin(get(BASE + "/grupos")))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$[*].groupId", hasItem("nexus.prueba.grupo"))));
        mvc.perform(admin(post(BASE + "/grupos/nexus.prueba.grupo/offsets"))
                        .content("{\"topico\":\"nexus.ventas.eventos\",\"estrategia\":\"EARLIEST\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("EMPTY"));
        mvc.perform(admin(get(BASE + "/grupos/no-existe"))).andExpect(status().isNotFound());
        mvc.perform(admin(delete(BASE + "/grupos/nexus.prueba.grupo"))).andExpect(status().isNoContent());
    }
}
