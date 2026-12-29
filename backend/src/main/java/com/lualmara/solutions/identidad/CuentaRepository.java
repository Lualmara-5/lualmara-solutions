package com.lualmara.solutions.identidad;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

interface CuentaRepository extends JpaRepository<Cuenta, Long> {

    Optional<Cuenta> findByCorreo(String correo);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Cuenta> findForUpdateByCorreo(String correo);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Cuenta> findForUpdateById(Long id);

    boolean existsByIdAndRevision(Long id, long revision);

    @Query(value = """
            SELECT c.id, c.correo, c.nombre, carga.activas AS "solicitudesActivas", carga.limite
            FROM cuentas c
            JOIN cuenta_roles rol ON rol.cuenta_id = c.id AND rol.rol = 'RESPONSABLE'
            JOIN cuenta_categorias categoria ON categoria.cuenta_id = c.id AND categoria.categoria_codigo = :categoria
            JOIN cargas_responsables carga ON carga.cuenta_id = c.id
            WHERE carga.disponible AND carga.activas < carga.limite
              AND c.id IS DISTINCT FROM :solicitanteId AND c.id IS DISTINCT FROM :responsableActual
            ORDER BY carga.activas, c.nombre, c.id
            """, nativeQuery = true)
    List<CargaCandidato> buscarCandidatos(
            @Param("categoria") String categoria, @Param("solicitanteId") Long solicitanteId,
            @Param("responsableActual") Long responsableActual
    );

    @Query(value = """
            SELECT activas AS "solicitudesActivas", limite FROM cargas_responsables WHERE cuenta_id = :id
            """, nativeQuery = true)
    CargaResponsable consultarCarga(@Param("id") Long id);

    interface CargaCandidato extends CargaResponsable {
        Long getId();
        String getCorreo();
        String getNombre();
    }

    interface CargaResponsable {
        long getSolicitudesActivas();
        int getLimite();
    }
}
