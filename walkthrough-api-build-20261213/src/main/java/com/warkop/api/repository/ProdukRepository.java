
package com.warkop.api.repository;

import com.warkop.api.entity.Produk;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProdukRepository extends JpaRepository<Produk, Integer> {

    // Pencarian produk berdasarkan nama
    List<Produk> findByNamaProdukContainingIgnoreCase(String namaProduk);

    // Mengambil produk yang aktif
    List<Produk> findByAktifTrue();

    // Mengambil produk berdasarkan kategori
    List<Produk> findByKategoriIdKategori(Integer idKategori);

    // Mengambil produk dengan penguncian database
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Produk p WHERE p.idProduk = :id")
    Optional<Produk> cariProdukDenganLock(@Param("id") Integer id);
}
