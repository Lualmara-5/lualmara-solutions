package com.lualmara.solutions;

import com.lualmara.solutions.identidad.ComandoCuentas;
import com.lualmara.solutions.identidad.Cuentas;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class BackendApplication {

    public static void main(String[] args) {
        if (args.length > 0 && args[0].equals("cuentas")) {
            var aplicacion = new SpringApplication(BackendApplication.class);
            aplicacion.setWebApplicationType(WebApplicationType.NONE);
            try (var contexto = aplicacion.run()) {
                ComandoCuentas.ejecutar(contexto.getBean(Cuentas.class), args);
            }
            return;
        }
        SpringApplication.run(BackendApplication.class, args);
    }
}
