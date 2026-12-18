
package com.warkop.api.repository;

import com.warkop.api.entity.Pegawai;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PegawaiRepository extends JpaRepository<Pegawai, Integer> {

    Optional<Pegawai> findByUsername(String username);

    boolean existsByUsername(String username);

    List<Pegawai> findByAktifTrue();

    long countByAktifTrue();

    List<Pegawai> findByPeran(String peran);
}
