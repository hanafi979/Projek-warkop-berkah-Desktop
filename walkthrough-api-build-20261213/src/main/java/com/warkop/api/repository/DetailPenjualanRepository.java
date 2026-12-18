
package com.warkop.api.repository;

import com.warkop.api.entity.DetailPenjualan;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Collection;
import org.springframework.data.jpa.repository.EntityGraph;

@Repository
public interface DetailPenjualanRepository extends JpaRepository<DetailPenjualan, Long> {

    List<DetailPenjualan> findByPenjualanIdPenjualan(Long idPenjualan);

    @EntityGraph(attributePaths = "produk")
    List<DetailPenjualan> findByPenjualanIdPenjualanIn(
            Collection<Long> idPenjualan);
}
