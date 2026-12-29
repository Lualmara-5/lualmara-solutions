package com.lualmara.solutions;

import com.lualmara.solutions.demo.DatosDemo;
import com.lualmara.solutions.identidad.ComandoCuentas;
import com.lualmara.solutions.identidad.Cuentas;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.io.IOException;

@SpringBootApplication
public class BackendApplication {

    public static void main(String[] args) throws IOException {
        boolean prepararDemo = args.length == 2 && args[0].equals("demo") && args[1].equals("preparar");
        if (prepararDemo || (args.length > 0 && args[0].equals("cuentas"))) {
            var aplicacion = new SpringApplication(BackendApplication.class);
            aplicacion.setWebApplicationType(WebApplicationType.NONE);
            try (var contexto = aplicacion.run()) {
                if (prepararDemo) {
                    contexto.getBean(DatosDemo.class).preparar();
                } else {
                    ComandoCuentas.ejecutar(contexto.getBean(Cuentas.class), args);
                }
            }
            return;
        }
        SpringApplication.run(BackendApplication.class, args);
    }
}
