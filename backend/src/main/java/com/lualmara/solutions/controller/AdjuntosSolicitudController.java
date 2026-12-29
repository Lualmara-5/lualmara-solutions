package com.lualmara.solutions.controller;

import com.lualmara.solutions.dto.AdjuntosSolicitudResponse;
import com.lualmara.solutions.dto.RetirarAdjuntoSolicitudRequest;
import com.lualmara.solutions.identidad.UsuarioAutenticado;
import com.lualmara.solutions.service.AdjuntosSolicitudService;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/solicitudes/{id}/adjuntos")
public class AdjuntosSolicitudController {

    private final AdjuntosSolicitudService adjuntos;

    public AdjuntosSolicitudController(AdjuntosSolicitudService adjuntos) {
        this.adjuntos = adjuntos;
    }

    @GetMapping
    public AdjuntosSolicitudResponse listar(@AuthenticationPrincipal UsuarioAutenticado usuario,
                                           @PathVariable("id") Long id) {
        return adjuntos.listar(usuario, id);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public void subir(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id,
                      @RequestParam("archivo") List<MultipartFile> archivos) throws IOException {
        if (archivos.size() != 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Envía un archivo por carga.");
        }
        adjuntos.subir(usuario, id, archivos.getFirst());
    }

    @GetMapping("/{adjuntoId}")
    public ResponseEntity<byte[]> descargar(@AuthenticationPrincipal UsuarioAutenticado usuario,
                                             @PathVariable("id") Long id, @PathVariable("adjuntoId") Long adjuntoId) {
        var archivo = adjuntos.descargar(usuario, id, adjuntoId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(archivo.nombre(), StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.parseMediaType(archivo.tipoContenido()))
                .body(archivo.contenido());
    }

    @PostMapping("/{adjuntoId}/retiro")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retirar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id,
                        @PathVariable("adjuntoId") Long adjuntoId,
                        @Valid @RequestBody(required = false) RetirarAdjuntoSolicitudRequest datos) {
        adjuntos.retirar(usuario, id, adjuntoId, datos == null ? null : datos.motivo());
    }
}
