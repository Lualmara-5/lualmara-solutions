package com.lualmara.solutions.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Instant;

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Profile("!test")
@EnableScheduling
class ProgramacionRecordatorios {

    private final RecordatoriosSolucionService recordatorios;

    ProgramacionRecordatorios(RecordatoriosSolucionService recordatorios) {
        this.recordatorios = recordatorios;
    }

    @Scheduled(fixedDelayString = "PT15M")
    void revisar() {
        Instant ahora = Instant.now();
        boolean loteCompleto;
        do {
            loteCompleto = recordatorios.generarLote(ahora);
        } while (loteCompleto);
    }
}
