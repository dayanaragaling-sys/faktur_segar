package com.segarinti.pos.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.segarinti.pos.databinding.ActivitySaleDetailBinding
import com.segarinti.pos.databinding.ItemCartBinding
import com.segarinti.pos.model.SaleDetailHeader
import com.segarinti.pos.model.SaleDetailLine
import com.segarinti.pos.network.SessionManager
import com.segarinti.pos.printer.BluetoothThermalPrinter
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

class SaleDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySaleDetailBinding
    private lateinit var session: SessionManager
    private lateinit var printer: BluetoothThermalPrinter

    private var currentHeader: SaleDetailHeader? = null
    private var currentItems: List<SaleDetailLine> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySaleDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        session = SessionManager(this)
        printer = BluetoothThermalPrinter(this)
        binding.rvDetailItems.layoutManager = LinearLayoutManager(this)

        val invoiceId = intent.getStringExtra("id_transaksi") ?: ""
        binding.btnBackDetail.setOnClickListener { finish() }

        binding.btnPrintDetailThermal.setOnClickListener {
            val h = currentHeader ?: return@setOnClickListener
            val mac = session.getPrinterMac()
            if (mac.isEmpty()) {
                Toast.makeText(this, "Pilih printer Bluetooth di halaman utama terlebih dahulu.", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            lifecycleScope.launch {
                val res = printer.printReceipt58mm(mac, h, currentItems)
                res.onSuccess {
                    Toast.makeText(this@SaleDetailActivity, "Nota berhasil dicetak!", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(this@SaleDetailActivity, it.message, Toast.LENGTH_LONG).show()
                }
            }
        }

        loadDetail(invoiceId)
    }

    private fun loadDetail(invoiceId: String) {
        lifecycleScope.launch {
            try {
                val res = session.createApi().getSaleDetail(invoiceId)
                if (res.success && res.header != null && res.items != null) {
                    val h = res.header
                    currentHeader = h
                    currentItems = res.items

                    binding.tvDetailHeaderInfo.text = """
                        No. Faktur : ${h.idTransaksi}
                        Tanggal    : ${h.tanggal} ${h.jam}
                        Customer   : ${h.namaCustomer}
                        Alamat     : ${h.alamat}
                        Sales      : ${h.namaSales}
                        Admin      : ${h.namaPegawai} (${h.namaCabang})
                    """.trimIndent()

                    binding.rvDetailItems.adapter = DetailLineAdapter(res.items)

                    binding.tvDetailTotals.text = """
                        Subtotal    : Rp ${formatRp(h.subtotal)}
                        Diskon      : Rp ${formatRp(h.discount)}
                        TOTAL       : Rp ${formatRp(h.jumlah)}
                        Bayar       : Rp ${formatRp(h.bayar)}
                        Sisa Piutang: Rp ${formatRp(h.sisa)}
                        Jatuh Tempo : ${h.tglJthtempo}
                    """.trimIndent()
                }
            } catch (e: Exception) {
                Toast.makeText(this@SaleDetailActivity, "Gagal memuat detail: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun formatRp(n: Int): String = NumberFormat.getInstance(Locale("in", "ID")).format(n)

    inner class DetailLineAdapter(private val list: List<SaleDetailLine>) :
        RecyclerView.Adapter<DetailLineAdapter.VH>() {
        inner class VH(val b: ItemCartBinding) : RecyclerView.ViewHolder(b.root)
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            VH(ItemCartBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        override fun getItemCount() = list.size
        override fun onBindViewHolder(holder: VH, position: Int) {
            val it = list[position]
            holder.b.btnRemoveCart.visibility = android.view.View.GONE
            holder.b.tvCartName.text = "${it.namaObat} [${it.kondisi}]"
            holder.b.tvCartSub.text = "${it.qty} ${it.satuan} x Rp ${formatRp(it.hargaJual)} = Rp ${formatRp(it.total)}"
        }
    }
}
