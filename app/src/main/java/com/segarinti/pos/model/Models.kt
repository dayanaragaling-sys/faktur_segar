package com.segarinti.pos.model

import com.google.gson.annotations.SerializedName

data class LoginRequest(
    val userid: String,
    val password: String
)

data class LoginResponse(
    val success: Boolean,
    val message: String,
    val user: UserSession?
)

data class UserSession(
    @SerializedName("user_id") val userId: String,
    @SerializedName("user_name") val userName: String,
    @SerializedName("branch_id") val branchId: String,
    @SerializedName("branch_name") val branchName: String
)

data class InitSaleResponse(
    val success: Boolean,
    val customers: List<CustomerItem>,
    val sales: List<SalesPersonItem>,
    @SerializedName("default_due_date") val defaultDueDate: String
)

data class CustomerItem(
    @SerializedName("id_customer") val idCustomer: String,
    @SerializedName("nama_customer") val namaCustomer: String,
    @SerializedName("status_customer") val statusCustomer: String,
    @SerializedName("price_tier") val priceTier: Int
) {
    override fun toString(): String = "$namaCustomer ($statusCustomer)"
}

data class SalesPersonItem(
    @SerializedName("id_sales") val idSales: String,
    @SerializedName("nama_sales") val namaSales: String
) {
    override fun toString(): String = namaSales
}

data class ProductsResponse(
    val success: Boolean,
    val products: List<ProductStockItem>
)

data class ProductStockItem(
    @SerializedName("kd_obat") val kdObat: String,
    @SerializedName("nama_obat") val namaObat: String,
    val satuan: String,
    @SerializedName("kondisi_barang") val kondisiBarang: String,
    @SerializedName("harga_beli") val hargaBeli: Int,
    @SerializedName("harga_jual") val hargaJual: Int,
    @SerializedName("harga_jual2") val hargaJual2: Int,
    @SerializedName("harga_jual3") val hargaJual3: Int,
    @SerializedName("harga_jual4") val hargaJual4: Int,
    val stock: Double
) {
    fun priceForTier(tier: Int): Int = when (tier) {
        2 -> hargaJual2
        3 -> hargaJual3
        4 -> hargaJual4
        else -> hargaJual
    }
}

data class CartItem(
    @SerializedName("kd_obat") val kdObat: String,
    @SerializedName("nama_obat") val namaObat: String,
    val satuan: String,
    val condition: String,
    @SerializedName("harga_beli") val hargaBeli: Int,
    var qty: Double,
    @SerializedName("harga_jual") var hargaJual: Int
) {
    val key: String get() = "$kdObat|$condition|$hargaBeli"
    val lineTotal: Int get() = Math.round(qty * hargaJual).toInt()
}

data class SaveSaleRequest(
    @SerializedName("user_id") val userId: String,
    @SerializedName("branch_id") val branchId: String,
    @SerializedName("id_customer") val idCustomer: String,
    @SerializedName("id_sales") val idSales: String,
    @SerializedName("due_date") val dueDate: String,
    val discount: Int,
    val bayar: Int,
    @SerializedName("payment_type") val paymentType: String,
    val items: List<CartItem>
)

data class SaveSaleResponse(
    val success: Boolean,
    val message: String,
    @SerializedName("id_transaksi") val idTransaksi: String?
)

data class HistorySalesResponse(
    val success: Boolean,
    val data: List<SaleHistoryItem>
)

data class SaleHistoryItem(
    @SerializedName("id_transaksi") val idTransaksi: String,
    val tanggal: String,
    val jam: String,
    @SerializedName("nama_customer") val namaCustomer: String,
    @SerializedName("nama_sales") val namaSales: String,
    @SerializedName("nama_pegawai") val namaPegawai: String,
    @SerializedName("nama_cabang") val namaCabang: String,
    val subtotal: Int,
    val discount: Int,
    val jumlah: Int,
    val bayar: Int,
    val sisa: Int,
    @SerializedName("tgl_jthtempo") val tglJthtempo: String
)

data class SaleDetailResponse(
    val success: Boolean,
    val message: String?,
    val header: SaleDetailHeader?,
    val items: List<SaleDetailLine>?
)

data class SaleDetailHeader(
    @SerializedName("id_transaksi") val idTransaksi: String,
    val tanggal: String,
    val jam: String,
    @SerializedName("nama_customer") val namaCustomer: String,
    val alamat: String,
    val notelp: String,
    @SerializedName("nama_sales") val namaSales: String,
    @SerializedName("nama_pegawai") val namaPegawai: String,
    @SerializedName("nama_cabang") val namaCabang: String,
    val subtotal: Int,
    val discount: Int,
    val jumlah: Int,
    val bayar: Int,
    val sisa: Int,
    @SerializedName("tgl_jthtempo") val tglJthtempo: String
)

data class SaleDetailLine(
    @SerializedName("kd_obat") val kdObat: String,
    @SerializedName("nama_obat") val namaObat: String,
    val kondisi: String,
    val qty: Double,
    val satuan: String,
    @SerializedName("harga_jual") val hargaJual: Int,
    val total: Int
)
