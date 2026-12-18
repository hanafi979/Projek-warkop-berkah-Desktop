-- Rancangan awal skema Sistem Informasi Penjualan Warkop.
-- Asumsi relasi: kategori memiliki banyak produk; pegawai melayani banyak penjualan;
-- penjualan memiliki banyak detail dan pembayaran; setiap detail merujuk satu produk.
-- Nama database dapat disesuaikan sebelum dijalankan.

CREATE DATABASE IF NOT EXISTS sistem_informasi_warkop_walkthrough_20261213_01
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE sistem_informasi_warkop_walkthrough_20261213_01;

-- Menyimpan data pegawai yang melayani transaksi.
CREATE TABLE IF NOT EXISTS pegawai (
    id_pegawai INT UNSIGNED NOT NULL AUTO_INCREMENT,
    nama_pegawai VARCHAR(100) NOT NULL,
    username VARCHAR(50) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    peran VARCHAR(30) NOT NULL DEFAULT 'kasir',
    telepon VARCHAR(20) NULL,
    aktif BOOLEAN NOT NULL DEFAULT TRUE,
    dibuat_pada TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id_pegawai),
    UNIQUE KEY uq_pegawai_username (username)
) ENGINE=InnoDB;

-- Mengelompokkan produk berdasarkan kategori.
CREATE TABLE IF NOT EXISTS kategori (
    id_kategori INT UNSIGNED NOT NULL AUTO_INCREMENT,
    nama_kategori VARCHAR(100) NOT NULL,
    deskripsi VARCHAR(255) NULL,
    PRIMARY KEY (id_kategori),
    UNIQUE KEY uq_kategori_nama (nama_kategori)
) ENGINE=InnoDB;

-- Menyimpan katalog produk dan harga jual saat ini.
CREATE TABLE IF NOT EXISTS produk (
    id_produk INT UNSIGNED NOT NULL AUTO_INCREMENT,
    id_kategori INT UNSIGNED NOT NULL,
    nama_produk VARCHAR(120) NOT NULL,
    harga DECIMAL(12,2) NOT NULL,
    stok INT UNSIGNED NOT NULL DEFAULT 0,
    aktif BOOLEAN NOT NULL DEFAULT TRUE,
    PRIMARY KEY (id_produk),
    KEY idx_produk_kategori (id_kategori),
    CONSTRAINT fk_produk_kategori
        FOREIGN KEY (id_kategori) REFERENCES kategori (id_kategori)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT chk_produk_harga CHECK (harga >= 0)
) ENGINE=InnoDB;

-- Mencatat transaksi penjualan beserta pegawai yang melayani.
CREATE TABLE IF NOT EXISTS penjualan (
    id_penjualan BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    id_pegawai INT UNSIGNED NOT NULL,
    tanggal_penjualan DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    total DECIMAL(14,2) NOT NULL DEFAULT 0.00,
    status VARCHAR(20) NOT NULL DEFAULT 'selesai',
    PRIMARY KEY (id_penjualan),
    KEY idx_penjualan_pegawai (id_pegawai),
    KEY idx_penjualan_tanggal (tanggal_penjualan),
    CONSTRAINT fk_penjualan_pegawai
        FOREIGN KEY (id_pegawai) REFERENCES pegawai (id_pegawai)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT chk_penjualan_total CHECK (total >= 0)
) ENGINE=InnoDB;

-- Merinci produk, kuantitas, dan harga produk pada setiap penjualan.
-- harga_satuan disimpan agar histori transaksi tidak berubah saat harga katalog diperbarui.
CREATE TABLE IF NOT EXISTS detail_penjualan (
    id_detail BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    id_penjualan BIGINT UNSIGNED NOT NULL,
    id_produk INT UNSIGNED NOT NULL,
    kuantitas INT UNSIGNED NOT NULL,
    harga_satuan DECIMAL(12,2) NOT NULL,
    subtotal DECIMAL(14,2) NOT NULL,
    PRIMARY KEY (id_detail),
    KEY idx_detail_penjualan (id_penjualan),
    KEY idx_detail_produk (id_produk),
    CONSTRAINT fk_detail_penjualan_penjualan
        FOREIGN KEY (id_penjualan) REFERENCES penjualan (id_penjualan)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT fk_detail_penjualan_produk
        FOREIGN KEY (id_produk) REFERENCES produk (id_produk)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT chk_detail_kuantitas CHECK (kuantitas > 0),
    CONSTRAINT chk_detail_harga CHECK (harga_satuan >= 0),
    CONSTRAINT chk_detail_subtotal CHECK (subtotal >= 0)
) ENGINE=InnoDB;

-- Mencatat satu atau lebih pembayaran yang terkait dengan suatu penjualan.
CREATE TABLE IF NOT EXISTS pembayaran (
    id_pembayaran BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    id_penjualan BIGINT UNSIGNED NOT NULL,
    tanggal_pembayaran DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    metode VARCHAR(30) NOT NULL,
    jumlah_bayar DECIMAL(14,2) NOT NULL,
    PRIMARY KEY (id_pembayaran),
    UNIQUE KEY uq_pembayaran_penjualan (id_penjualan),
    CONSTRAINT fk_pembayaran_penjualan
        FOREIGN KEY (id_penjualan) REFERENCES penjualan (id_penjualan)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT chk_pembayaran_jumlah CHECK (jumlah_bayar > 0)
) ENGINE=InnoDB;

