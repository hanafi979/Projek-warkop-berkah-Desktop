
package com.warkop.api.service;

import com.warkop.api.dto.PenjualanRequest;
import com.warkop.api.dto.DetailPenjualanRequest;
import com.warkop.api.dto.DetailPenjualanResponse;
import com.warkop.api.dto.PembayaranResponse;
import com.warkop.api.dto.PenjualanResponse;
import com.warkop.api.exception.StatusTransaksiTidakValidException;
import com.warkop.api.entity.*;
import com.warkop.api.repository.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Service
public class PenjualanService {

    private final PenjualanRepository penjualanRepository;
    private final DetailPenjualanRepository detailRepository;
    private final PembayaranRepository pembayaranRepository;
    private final PegawaiRepository pegawaiRepository;
    private final ProdukRepository produkRepository;

    public PenjualanService(
            PenjualanRepository penjualanRepository,
            DetailPenjualanRepository detailRepository,
            PembayaranRepository pembayaranRepository,
            PegawaiRepository pegawaiRepository,
            ProdukRepository produkRepository) {

        this.penjualanRepository = penjualanRepository;
        this.detailRepository = detailRepository;
        this.pembayaranRepository = pembayaranRepository;
        this.pegawaiRepository = pegawaiRepository;
        this.produkRepository = produkRepository;
    }

    @Transactional(readOnly = true)
    public List<PenjualanResponse> getAllPenjualan() {
        List<Penjualan> penjualan = penjualanRepository.findAllWithPegawai();
        if (penjualan.isEmpty()) {
            return List.of();
        }

        List<Long> idPenjualan = penjualan.stream()
                .map(Penjualan::getIdPenjualan)
                .toList();

        Map<Long, List<DetailPenjualan>> detailPerPenjualan = detailRepository
                .findByPenjualanIdPenjualanIn(idPenjualan)
                .stream()
                .collect(Collectors.groupingBy(
                        detail -> detail.getPenjualan().getIdPenjualan()));

        Map<Long, Pembayaran> pembayaranPerPenjualan = pembayaranRepository
                .findByPenjualanIdPenjualanIn(idPenjualan)
                .stream()
                .collect(Collectors.toMap(
                        pembayaran -> pembayaran.getPenjualan().getIdPenjualan(),
                        pembayaran -> pembayaran));

        return penjualan.stream()
                .map(item -> ubahKeResponse(
                        item,
                        detailPerPenjualan.getOrDefault(
                                item.getIdPenjualan(), List.of()),
                        pembayaranPerPenjualan.get(item.getIdPenjualan())))
                .toList();
    }

    @Transactional(readOnly = true)
    public PenjualanResponse getPenjualanById(Long id) {
        Penjualan penjualan = penjualanRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Penjualan tidak ditemukan."));

        return ubahKeResponse(penjualan);
    }

    @Transactional(readOnly = true)
    public List<PenjualanResponse> getPesananMenungguPembayaran() {
        List<Penjualan> penjualan = penjualanRepository
                .findByStatusOrderByTanggalPenjualanDescIdPenjualanDesc("menunggu_pembayaran");
        if (penjualan.isEmpty()) {
            return List.of();
        }
        List<Long> ids = penjualan.stream().map(Penjualan::getIdPenjualan).toList();
        Map<Long, List<DetailPenjualan>> detailPerPenjualan = detailRepository
                .findByPenjualanIdPenjualanIn(ids)
                .stream()
                .collect(Collectors.groupingBy(d -> d.getPenjualan().getIdPenjualan()));
        return penjualan.stream()
                .map(item -> ubahKeResponse(item,
                        detailPerPenjualan.getOrDefault(item.getIdPenjualan(), List.of()), null))
                .toList();
    }

    private PenjualanResponse ubahKeResponse(Penjualan penjualan) {
        List<DetailPenjualan> detail = detailRepository
                .findByPenjualanIdPenjualan(penjualan.getIdPenjualan());
        Pembayaran pembayaran = pembayaranRepository
                .findByPenjualanIdPenjualan(penjualan.getIdPenjualan())
                .orElse(null);
        return ubahKeResponse(penjualan, detail, pembayaran);
    }

    private PenjualanResponse ubahKeResponse(
            Penjualan penjualan,
            List<DetailPenjualan> detail,
            Pembayaran pembayaran) {
        List<DetailPenjualanResponse> detailResponse = detail
                .stream()
                .map(itemDetail -> new DetailPenjualanResponse(
                        itemDetail.getProduk().getIdProduk(),
                        itemDetail.getProduk().getNamaProduk(),
                        itemDetail.getKuantitas(),
                        itemDetail.getHargaSatuan(),
                        itemDetail.getSubtotal()))
                .toList();

        PembayaranResponse pembayaranResponse = pembayaran == null
                ? null
                : new PembayaranResponse(
                        pembayaran.getIdPembayaran(),
                        pembayaran.getMetode(),
                        pembayaran.getJumlahBayar(),
                        pembayaran.getTanggalPembayaran());

        Pegawai pegawai = penjualan.getPegawai();
        return new PenjualanResponse(
                penjualan.getIdPenjualan(),
                pegawai.getIdPegawai(),
                pegawai.getNamaPegawai(),
                penjualan.getTanggalPenjualan(),
                penjualan.getTotal(),
                penjualan.getStatus(),
                detailResponse,
                pembayaranResponse);
    }

    @Transactional
    public PenjualanResponse tambahPenjualan(PenjualanRequest request, Integer authenticatedPegawaiId) {
        if (request == null) {
            throw new IllegalArgumentException("Data penjualan wajib diisi.");
        }
        String metode = normalizeMethod(request == null ? null : request.getMetode());
        return buatPenjualan(request, authenticatedPegawaiId, "selesai", metode);
    }

    @Transactional
    public PenjualanResponse buatPesananMenungguPembayaran(
            PenjualanRequest request, Integer authenticatedPegawaiId) {
        return buatPenjualan(request, authenticatedPegawaiId, "menunggu_pembayaran", null);
    }

    @Transactional
    public PenjualanResponse konfirmasiPembayaran(
            Long idPenjualan, String metodeRequest, Integer authenticatedPegawaiId) {
        String metode = normalizeMethod(metodeRequest);
        Pegawai pegawai = cariPegawaiAktif(authenticatedPegawaiId);
        Penjualan penjualan = penjualanRepository.findByIdForUpdate(idPenjualan)
                .orElseThrow(() -> new IllegalArgumentException("Penjualan tidak ditemukan."));
        if (!"menunggu_pembayaran".equals(penjualan.getStatus())) {
            throw new StatusTransaksiTidakValidException(
                    "Pembayaran hanya dapat dikonfirmasi untuk pesanan yang menunggu pembayaran.");
        }
        if (pembayaranRepository.findByPenjualanIdPenjualan(idPenjualan).isPresent()) {
            throw new StatusTransaksiTidakValidException(
                    "Pembayaran untuk penjualan ini sudah tercatat.");
        }

        Pembayaran pembayaran = new Pembayaran();
        pembayaran.setPenjualan(penjualan);
        pembayaran.setMetode(metode);
        pembayaran.setJumlahBayar(penjualan.getTotal());
        pembayaranRepository.save(pembayaran);
        penjualan.setStatus("selesai");
        penjualanRepository.save(penjualan);
        return ubahKeResponse(penjualan, detailRepository
                .findByPenjualanIdPenjualan(idPenjualan), pembayaran);
    }

    @Transactional
    public PenjualanResponse batalkanPesananMenungguPembayaran(
            Long idPenjualan, Integer authenticatedPegawaiId) {
        cariPegawaiAktif(authenticatedPegawaiId);
        Penjualan penjualan = penjualanRepository.findByIdForUpdate(idPenjualan)
                .orElseThrow(() -> new IllegalArgumentException("Penjualan tidak ditemukan."));
        if (!"menunggu_pembayaran".equals(penjualan.getStatus())) {
            throw new StatusTransaksiTidakValidException(
                    "Hanya pesanan yang menunggu pembayaran yang dapat dibatalkan.");
        }
        if (pembayaranRepository.findByPenjualanIdPenjualan(idPenjualan).isPresent()) {
            throw new StatusTransaksiTidakValidException(
                    "Pesanan dengan pembayaran tercatat tidak dapat dibatalkan.");
        }

        List<DetailPenjualan> details = detailRepository
                .findByPenjualanIdPenjualan(idPenjualan);
        Map<Integer, Integer> quantityByProduct = new TreeMap<>();
        for (DetailPenjualan detail : details) {
            quantityByProduct.merge(detail.getProduk().getIdProduk(), detail.getKuantitas(),
                    Math::addExact);
        }
        Map<Integer, Produk> lockedProducts = new TreeMap<>();
        quantityByProduct.keySet().forEach(productId -> lockedProducts.put(productId,
                produkRepository.cariProdukDenganLock(productId)
                        .orElseThrow(() -> new IllegalStateException(
                                "Produk untuk pesanan tidak ditemukan saat pengembalian stok."))));
        quantityByProduct.forEach((productId, quantity) -> {
            Produk product = lockedProducts.get(productId);
            product.setStok(Math.addExact(product.getStok(), quantity));
            produkRepository.save(product);
        });
        penjualan.setStatus("dibatalkan");
        penjualanRepository.save(penjualan);
        return ubahKeResponse(penjualan, details, null);
    }

    private PenjualanResponse buatPenjualan(PenjualanRequest request,
            Integer authenticatedPegawaiId, String status, String metodePembayaran) {
        if (request == null) {
            throw new IllegalArgumentException("Data penjualan wajib diisi.");
        }
        if (authenticatedPegawaiId == null || authenticatedPegawaiId <= 0) {
            throw new IllegalArgumentException("Identitas pegawai terautentikasi tidak valid.");
        }
        if (request.getDetail() == null || request.getDetail().isEmpty()) {
            throw new IllegalArgumentException("Detail penjualan tidak boleh kosong.");
        }
        Pegawai pegawai = cariPegawaiAktif(authenticatedPegawaiId);

        Penjualan penjualan = new Penjualan();
        penjualan.setPegawai(pegawai);
        penjualan.setTotal(BigDecimal.ZERO);
        penjualan.setStatus(status);
        penjualan = penjualanRepository.save(penjualan);

        for (DetailPenjualanRequest item : request.getDetail()) {
            if (item == null || item.getIdProduk() == null
                    || item.getKuantitas() == null || item.getKuantitas() <= 0) {
                throw new IllegalArgumentException("Data produk atau kuantitas tidak valid.");
            }
        }
        Map<Integer, Produk> products = new TreeMap<>();
        request.getDetail().stream().map(DetailPenjualanRequest::getIdProduk)
                .distinct().sorted().forEach(productId -> products.put(productId,
                        produkRepository.cariProdukDenganLock(productId)
                                .orElseThrow(() -> new IllegalArgumentException(
                                        "Produk tidak ditemukan."))));

        BigDecimal total = BigDecimal.ZERO;
        List<DetailPenjualan> details = new ArrayList<>();
        for (DetailPenjualanRequest item : request.getDetail()) {
            Produk product = products.get(item.getIdProduk());
            if (!Boolean.TRUE.equals(product.getAktif())) {
                throw new IllegalArgumentException("Produk " + product.getNamaProduk() + " tidak aktif.");
            }
            if (product.getStok() < item.getKuantitas()) {
                throw new IllegalArgumentException("Stok produk " + product.getNamaProduk()
                        + " tidak mencukupi.");
            }
            BigDecimal subtotal = product.getHarga().multiply(BigDecimal.valueOf(item.getKuantitas()));
            DetailPenjualan detail = new DetailPenjualan();
            detail.setPenjualan(penjualan);
            detail.setProduk(product);
            detail.setKuantitas(item.getKuantitas());
            detail.setHargaSatuan(product.getHarga());
            detail.setSubtotal(subtotal);
            details.add(detail);
            product.setStok(product.getStok() - item.getKuantitas());
            produkRepository.save(product);
            total = total.add(subtotal);
        }
        detailRepository.saveAll(details);
        penjualan.setTotal(total);
        penjualanRepository.save(penjualan);

        PembayaranResponse paymentResponse = null;
        if (metodePembayaran != null) {
            Pembayaran payment = new Pembayaran();
            payment.setPenjualan(penjualan);
            payment.setMetode(metodePembayaran);
            payment.setJumlahBayar(total);
            Pembayaran stored = pembayaranRepository.save(payment);
            paymentResponse = new PembayaranResponse(stored.getIdPembayaran(),
                    stored.getMetode(), stored.getJumlahBayar(), stored.getTanggalPembayaran());
        }
        List<DetailPenjualanResponse> detailResponse = details.stream()
                .map(detail -> new DetailPenjualanResponse(detail.getProduk().getIdProduk(),
                        detail.getProduk().getNamaProduk(), detail.getKuantitas(),
                        detail.getHargaSatuan(), detail.getSubtotal()))
                .toList();
        return new PenjualanResponse(penjualan.getIdPenjualan(), pegawai.getIdPegawai(),
                pegawai.getNamaPegawai(), penjualan.getTanggalPenjualan(), total, status,
                detailResponse, paymentResponse);
    }

    private Pegawai cariPegawaiAktif(Integer idPegawai) {
        if (idPegawai == null || idPegawai <= 0) {
            throw new IllegalArgumentException("Identitas pegawai terautentikasi tidak valid.");
        }
        Pegawai pegawai = pegawaiRepository.findById(idPegawai)
                .orElseThrow(() -> new IllegalArgumentException("Pegawai tidak ditemukan."));
        if (!Boolean.TRUE.equals(pegawai.getAktif())) {
            throw new IllegalArgumentException("Pegawai tidak aktif.");
        }
        return pegawai;
    }

    private String normalizeMethod(String raw) {
        String method = raw == null ? null : raw.trim();
        if (method == null || method.isEmpty()) {
            throw new IllegalArgumentException("Metode pembayaran wajib diisi.");
        }
        if ("tunai".equalsIgnoreCase(method)) return "Tunai";
        if ("qris".equalsIgnoreCase(method)) return "QRIS";
        throw new IllegalArgumentException("Metode pembayaran tidak valid. Gunakan Tunai atau QRIS.");
    }
}
