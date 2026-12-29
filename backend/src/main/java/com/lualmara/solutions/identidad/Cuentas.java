package com.lualmara.solutions.identidad;

import com.lualmara.solutions.exception.ConflictoSolicitudException;
import com.lualmara.solutions.repository.CategoriaSolicitudRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.regex.Pattern;

@Service
public class Cuentas implements UserDetailsService {

    private static final Pattern USUARIO = Pattern.compile("[a-z0-9_+%-]+(?:\\.[a-z0-9_+%-]+)*");
    private static final Pattern DOMINIO = Pattern.compile(
            "[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+");

    private final CuentaRepository cuentas;
    private final PasswordEncoder claves;
    private final JdbcTemplate auditoria;
    private final CategoriaSolicitudRepository categorias;
    private final String dominio;

    public Cuentas(
            CuentaRepository cuentas, PasswordEncoder claves, JdbcTemplate auditoria, CategoriaSolicitudRepository categorias,
            @Value("${app.identidad.dominio}") String dominio
    ) {
        this.cuentas = cuentas;
        this.claves = claves;
        this.auditoria = auditoria;
        this.categorias = categorias;
        this.dominio = normalizar(dominio);
        if (this.dominio.length() > 189 || !DOMINIO.matcher(this.dominio).matches()) {
            throw new IllegalArgumentException("Configura un dominio corporativo válido.");
        }
    }

    @Bean
    static PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Override
    @Transactional(readOnly = true)
    public UsuarioAutenticado loadUserByUsername(String nombreUsuario) {
        String usuario = normalizar(nombreUsuario);
        if (!usuarioValido(usuario)) {
            throw new UsernameNotFoundException("Usuario o contraseña incorrectos.");
        }
        return cuentas.findByCorreo(usuario + "@" + dominio)
                .map(cuenta -> new UsuarioAutenticado(usuario, cuenta))
                .orElseThrow(() -> new UsernameNotFoundException("Usuario o contraseña incorrectos."));
    }

    boolean sesionVigente(UsuarioAutenticado usuario) {
        return cuentas.existsByIdAndRevision(usuario.id(), usuario.revision());
    }

    @Transactional
    public void crear(String correo, String nombre, CharSequence clave) {
        String direccion = normalizar(correo);
        int arroba = direccion.indexOf('@');
        if (arroba < 1 || !usuarioValido(direccion.substring(0, arroba))
                || !direccion.substring(arroba + 1).equals(dominio)) {
            throw new IllegalArgumentException("Usa un correo válido de @" + dominio + ".");
        }
        String nombreVisible = nombre.strip();
        if (nombreVisible.isEmpty() || nombreVisible.length() > 120) {
            throw new IllegalArgumentException("El nombre debe tener entre 1 y 120 caracteres.");
        }
        if (clave.length() < 12 || StandardCharsets.UTF_8.encode(java.nio.CharBuffer.wrap(clave)).remaining() > 72) {
            throw new IllegalArgumentException("La contraseña debe tener al menos 12 caracteres y hasta 72 bytes.");
        }
        if (cuentas.findByCorreo(direccion).isPresent()) {
            throw new IllegalArgumentException("Ya existe una cuenta para ese correo.");
        }
        cuentas.save(new Cuenta(direccion, nombreVisible, claves.encode(clave)));
    }

    @Transactional
    public void actualizarRoles(String nombreUsuario, Set<Rol> adicionales) {
        Cuenta cuenta = buscarParaConfigurar(nombreUsuario);
        Set<Rol> roles = EnumSet.of(Rol.TRABAJADOR);
        roles.addAll(adicionales);
        guardarRoles(cuenta, roles, null, System.getProperty("user.name", "TI"));
    }

    @Transactional
    public void actualizarEspecialidades(String nombreUsuario, Set<String> codigos) {
        Cuenta cuenta = buscarParaConfigurar(nombreUsuario);
        if (!codigos.isEmpty() && !cuenta.roles.contains(Rol.RESPONSABLE)) {
            throw new IllegalArgumentException("La cuenta debe tener el rol RESPONSABLE.");
        }
        if (categorias.findAllById(codigos).size() != codigos.size()) {
            throw new IllegalArgumentException("Uno o más códigos de categoría no existen.");
        }
        if (!cuenta.especialidades.equals(codigos)) {
            cuenta.especialidades.clear();
            cuenta.especialidades.addAll(codigos);
        }
    }

    @Transactional(readOnly = true)
    public List<CandidatoResponsable> candidatos(String categoria, Long solicitanteId, Long responsableActual) {
        var cargas = cuentas.buscarCandidatos(categoria, solicitanteId, responsableActual);
        List<CandidatoResponsable> candidatos = new ArrayList<>(cargas.size());
        for (var carga : cargas) {
            String correo = carga.getCorreo();
            candidatos.add(new CandidatoResponsable(carga.getId().toString(), correo.substring(0, correo.indexOf('@')),
                    carga.getNombre(), carga.getSolicitudesActivas(), carga.getLimite(), candidatos.isEmpty()));
        }
        return candidatos;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void comprobarDisponibilidadParaCategoria(Long id, String categoria) {
        cuentas.findForUpdateById(id)
                .filter(cuenta -> cuenta.disponible && cuenta.roles.contains(Rol.RESPONSABLE)
                        && cuenta.especialidades.contains(categoria))
                .orElseThrow(() -> new ConflictoSolicitudException("El responsable ya no está disponible para esta categoría."));
        var carga = cuentas.consultarCarga(id);
        if (carga.getSolicitudesActivas() >= carga.getLimite()) {
            throw new ConflictoSolicitudException("El responsable ya alcanzó su límite de casos activos.");
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void bloquearCuentaParaCambiarCarga(Long id) {
        cuentas.findForUpdateById(id).orElseThrow();
    }

    @Transactional(readOnly = true)
    public Disponibilidad disponibilidad(UsuarioAutenticado usuario) {
        Cuenta cuenta = cuentas.findById(usuario.id()).filter(actual -> actual.roles.contains(Rol.RESPONSABLE))
                .orElseThrow(() -> new AccessDeniedException("Se requiere el rol RESPONSABLE."));
        return detalleDisponibilidad(cuenta);
    }

    @Transactional
    public Disponibilidad cambiarDisponibilidad(UsuarioAutenticado usuario, boolean disponible) {
        Cuenta cuenta = cuentas.findForUpdateById(usuario.id()).filter(actual -> actual.roles.contains(Rol.RESPONSABLE))
                .orElseThrow(() -> new AccessDeniedException("Se requiere el rol RESPONSABLE."));
        cuenta.disponible = disponible;
        return detalleDisponibilidad(cuenta);
    }

    private Disponibilidad detalleDisponibilidad(Cuenta cuenta) {
        var carga = cuentas.consultarCarga(cuenta.id);
        return new Disponibilidad(cuenta.disponible, carga.getSolicitudesActivas(), carga.getLimite(),
                carga.getSolicitudesActivas() >= carga.getLimite());
    }

    public record Disponibilidad(boolean disponible, long solicitudesActivas, int limite, boolean ocupada) {
    }

    @Transactional(readOnly = true)
    public Map<Long, ResponsableResumen> responsablesPorId(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return cuentas.findAllById(ids).stream()
                .collect(Collectors.toMap(cuenta -> cuenta.id, ResponsableResumen::de));
    }

    private Cuenta buscarParaConfigurar(String nombreUsuario) {
        String usuario = normalizar(nombreUsuario);
        if (!usuarioValido(usuario)) {
            throw new IllegalArgumentException("Usa el usuario corto.");
        }
        return cuentas.findForUpdateByCorreo(usuario + "@" + dominio)
                .orElseThrow(() -> new IllegalArgumentException("La cuenta no existe."));
    }

    @Transactional(readOnly = true)
    List<CuentaResumen> listarUsuarios(UsuarioAutenticado administrador) {
        exigirAdministrador(administrador);
        return cuentas.findAll(Sort.by("nombre", "id")).stream().map(CuentaResumen::de).toList();
    }

    @Transactional
    CuentaResumen actualizarRol(UsuarioAutenticado administrador, Long id, Rol rol, boolean asignado) {
        exigirAdministrador(administrador);
        if (rol != Rol.COORDINADOR && rol != Rol.RESPONSABLE) {
            throw new AccessDeniedException("Este rol se administra fuera de la interfaz.");
        }
        Cuenta cuenta = cuentas.findForUpdateById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "La cuenta no existe."));
        Set<Rol> roles = EnumSet.copyOf(cuenta.roles);
        if (asignado) {
            roles.add(rol);
        } else {
            roles.remove(rol);
        }
        guardarRoles(cuenta, roles, administrador.id(), null);
        return CuentaResumen.de(cuenta);
    }

    private void guardarRoles(Cuenta cuenta, Set<Rol> roles, Long autorId, String operador) {
        if (!cuenta.roles.equals(roles)) {
            for (Rol rol : Rol.values()) {
                boolean asignado = roles.contains(rol);
                if (cuenta.roles.contains(rol) != asignado) {
                    auditoria.update("""
                            INSERT INTO cambios_roles (cuenta_id, autor_id, operador, rol, asignado)
                            VALUES (?, ?, ?, ?, ?)
                            """, cuenta.id, autorId, operador, rol.name(), asignado);
                }
            }
            cuenta.roles.clear();
            cuenta.roles.addAll(roles);
            cuenta.revision++;
        }
    }

    private static void exigirAdministrador(UsuarioAutenticado usuario) {
        if (!usuario.tiene(Rol.ADMINISTRADOR)) {
            throw new AccessDeniedException("La administración de usuarios requiere el rol ADMINISTRADOR.");
        }
    }

    private static boolean usuarioValido(String usuario) {
        return usuario.length() <= 64 && USUARIO.matcher(usuario).matches();
    }

    private static String normalizar(String valor) {
        return valor.strip().toLowerCase(Locale.ROOT);
    }
}
