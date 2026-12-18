
package com.warkop.api.repository;

import com.warkop.api.entity.Kategori;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface KategoriRepository extends JpaRepository<Kategori, Integer> {
    
    boolean existsByNamaKategori(String namaKategori);
}
