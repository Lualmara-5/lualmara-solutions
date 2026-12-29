CREATE TABLE categorias_solicitud (
    codigo varchar(40) PRIMARY KEY,
    nombre varchar(100) NOT NULL UNIQUE,
    orden integer NOT NULL UNIQUE CHECK (orden > 0)
);

INSERT INTO categorias_solicitud (codigo, nombre, orden) VALUES
    ('ACCESO_CUENTAS', 'Acceso y cuentas', 10),
    ('EQUIPOS_PERIFERICOS', 'Equipos y periféricos', 20),
    ('SOFTWARE_APLICACIONES', 'Software y aplicaciones', 30),
    ('RED_CONECTIVIDAD', 'Red y conectividad', 40),
    ('RECURSOS_HUMANOS', 'Recursos humanos', 50),
    ('DOCUMENTOS_CERTIFICADOS', 'Documentos y certificados', 60),
    ('VACACIONES_PERMISOS', 'Vacaciones y permisos', 70),
    ('NOMINA_BENEFICIOS', 'Nómina y beneficios', 80),
    ('INSTALACIONES_SERVICIOS', 'Instalaciones y servicios internos', 90),
    ('OTROS', 'Otros / No lo sé', 100);

ALTER TABLE solicitudes
    ADD COLUMN categoria_codigo varchar(40) REFERENCES categorias_solicitud(codigo);

CREATE INDEX solicitudes_por_categoria ON solicitudes (categoria_codigo);
