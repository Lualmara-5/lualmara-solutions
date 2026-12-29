package com.lualmara.solutions.controller;

import jakarta.servlet.http.Cookie;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

record SesionDePrueba(MockHttpSession sesion, Cookie csrf) {

    static final String CLAVE = "Clave-ficticia-para-pruebas";

    static SesionDePrueba entrar(MockMvc mvc, String usuario) throws Exception {
        MockHttpSession sesion = (MockHttpSession) mvc.perform(conCsrf(mvc, post("/api/sesion/entrar"))
                        .param("username", usuario).param("password", CLAVE))
                .andExpect(status().isNoContent())
                .andReturn().getRequest().getSession(false);
        assertNotNull(sesion);
        return new SesionDePrueba(sesion, obtenerCsrf(mvc));
    }

    static MockHttpServletRequestBuilder conCsrf(MockMvc mvc, MockHttpServletRequestBuilder peticion) throws Exception {
        Cookie csrf = obtenerCsrf(mvc);
        return peticion.cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue());
    }

    private static Cookie obtenerCsrf(MockMvc mvc) throws Exception {
        Cookie csrf = mvc.perform(get("/api/sesion/csrf"))
                .andExpect(status().isNoContent())
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(csrf);
        return csrf;
    }

    <B extends AbstractMockHttpServletRequestBuilder<B>> B aplicar(B peticion) {
        return peticion.session(sesion).cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue());
    }
}
