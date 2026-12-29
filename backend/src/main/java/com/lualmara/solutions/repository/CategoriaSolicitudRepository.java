package com.lualmara.solutions.repository;

import com.lualmara.solutions.model.CategoriaSolicitud;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CategoriaSolicitudRepository extends JpaRepository<CategoriaSolicitud, String> {

    List<CategoriaSolicitud> findAllByOrderByOrdenAsc();
}
