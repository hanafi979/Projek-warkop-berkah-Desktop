
package com.warkop.api.repository;
import java.util.Optional;
import java.util.Collection;
import java.util.List;
import com.warkop.api.entity.Pembayaran;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;


@Repository
public interface PembayaranRepository extends JpaRepository<Pembayaran, Long> {

    Optional<Pembayaran> findByPenjualanIdPenjualan(Long idPenjualan);

    List<Pembayaran> findByPenjualanIdPenjualanIn(Collection<Long> idPenjualan);
}
