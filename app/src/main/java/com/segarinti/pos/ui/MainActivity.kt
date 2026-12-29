package com.segarinti.pos.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.tabs.TabLayout
import com.segarinti.pos.databinding.ActivityMainBinding
import com.segarinti.pos.databinding.ItemCartBinding
import com.segarinti.pos.databinding.ItemHistoryBinding
import com.segarinti.pos.databinding.ItemProductBinding
import com.segarinti.pos.model.*
import com.segarinti.pos.network.SessionManager
import com.segarinti.pos.printer.BluetoothThermalPrinter
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var session: SessionManager
    private lateinit var printer: BluetoothThermalPrinter
    private lateinit var currentUser: UserSession

    private var customerList: List<CustomerItem> = emptyList()
    private var salesList: List<SalesPersonItem> = emptyList()
    private var selectedCustomer: CustomerItem? = null
    private var selectedSales: SalesPersonItem? = null
    private var contextLocked = false

    private val cartItems = mutableListOf<CartItem>()
    private var lastSavedInvoiceId: String? = null

    private val btPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted.values.all { it }) {
            showBluetoothDeviceDialog()
        } else {
            Toast.makeText(this, "Izin Bluetooth diperlukan untuk cetak struk thermal", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        session = SessionManager(this)
        printer = BluetoothThermalPrinter(this)

        val user = session.getUser()
        if (user == null) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }
        currentUser = user

        binding.tvHeaderUser.text = "${currentUser.userName} • ${currentUser.branchName} (${currentUser.branchId})"
        updatePrinterStatusLabel()

        setupTabs()
        setupSaleControls()
        setupHistoryControls()
        loadInitialSaleData()
    }

    private fun updatePrinterStatusLabel() {
        val mac = session.getPrinterMac()
        val name = session.getPrinterName()
        binding.tvPrinterStatus.text = if (mac.isEmpty()) {
            "Printer Thermal 58mm: Belum dipilih (klik tombol Printer BT di kanan atas)"
        } else {
            "Printer Thermal 58mm Aktif: $name ($mac)"
        }
    }

    private fun setupTabs() {
        binding.tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                if (tab.position == 0) {
                    binding.layoutSaleTab.visibility = View.VISIBLE
                    binding.layoutHistoryTab.visibility = View.GONE
                } else {
                    binding.layoutSaleTab.visibility = View.GONE
                    binding.layoutHistoryTab.visibility = View.VISIBLE
                    loadHistorySales()
                }
            }
            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })

        binding.btnLogout.setOnClickListener {
            session.logout()
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }

        binding.btnSelectPrinter.setOnClickListener {
            ensureBluetoothPermissionAndPick()
        }
    }

    private fun ensureBluetoothPermissionAndPick() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val needConnect = ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
            val needScan = ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED
            if (needConnect || needScan) {
                btPermissionLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN))
                return
            }
        }
        showBluetoothDeviceDialog()
    }

    @SuppressLint("MissingPermission")
    private fun showBluetoothDeviceDialog() {
        val devices = printer.getPairedDevices()
        if (devices.isEmpty()) {
            Toast.makeText(
                this,
                "Tidak ada printer Bluetooth ter-pairing. Pasangkan printer di Pengaturan Bluetooth HP terlebih dahulu.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val labels = devices.map { "${it.name ?: "Printer"} (${it.address})" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Pilih Printer Thermal Bluetooth")
            .setItems(labels) { _, idx ->
                val dev = devices[idx]
                session.savePrinterAddress(dev.address, dev.name ?: "Thermal Printer")
                updatePrinterStatusLabel()
                Toast.makeText(this, "Printer dipilih: ${dev.name}", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun setupSaleControls() {
        binding.rvProducts.layoutManager = LinearLayoutManager(this)
        binding.rvCart.layoutManager = LinearLayoutManager(this)

        val payModes = listOf("Belum bayar / Piutang", "CASH", "TRANSFER")
        binding.spPaymentType.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, payModes)

        binding.btnLockContext.setOnClickListener {
            if (customerList.isEmpty() || salesList.isEmpty()) return@setOnClickListener
            selectedCustomer = customerList[binding.spCustomer.selectedItemPosition]
            selectedSales = salesList[binding.spSales.selectedItemPosition]
            contextLocked = true

            binding.spCustomer.isEnabled = false
            binding.spSales.isEnabled = false
            binding.etDueDate.isEnabled = false
            binding.btnLockContext.visibility = View.GONE
            binding.btnResetContext.visibility = View.VISIBLE
            binding.cardProductSearch.visibility = View.VISIBLE
            searchProducts("")
        }

        binding.btnResetContext.setOnClickListener {
            contextLocked = false
            selectedCustomer = null
            selectedSales = null
            cartItems.clear()
            refreshCartUI()

            binding.spCustomer.isEnabled = true
            binding.spSales.isEnabled = true
            binding.etDueDate.isEnabled = true
            binding.btnLockContext.visibility = View.VISIBLE
            binding.btnResetContext.visibility = View.GONE
            binding.cardProductSearch.visibility = View.GONE
        }

        binding.btnSearchProduct.setOnClickListener {
            searchProducts(binding.etSearchProduct.text.toString().trim())
        }

        binding.etDiscount.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { recalculateTotals() }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        binding.btnSaveSale.setOnClickListener {
            saveTransactionAndPrint()
        }

        binding.btnReprintLast.setOnClickListener {
            val inv = lastSavedInvoiceId ?: return@setOnClickListener
            fetchAndPrintInvoice(inv)
        }
    }

    private fun loadInitialSaleData() {
        lifecycleScope.launch {
            try {
                val res = session.createApi().initSale()
                if (res.success) {
                    customerList = res.customers
                    salesList = res.sales
                    binding.etDueDate.setText(res.defaultDueDate)
                    binding.spCustomer.adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, customerList)
                    binding.spSales.adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, salesList)
                }
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Gagal memuat data master: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun searchProducts(query: String) {
        lifecycleScope.launch {
            try {
                val res = session.createApi().getProducts(currentUser.branchId, query)
                if (res.success) {
                    binding.rvProducts.adapter = ProductAdapter(res.products) { product ->
                        showAddProductDialog(product)
                    }
                }
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Gagal mencari barang: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showAddProductDialog(product: ProductStockItem) {
        val tier = selectedCustomer?.priceTier ?: 1
        val defaultPrice = product.priceForTier(tier)

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 12)
        }
        val tvInfo = TextView(this).apply {
            text = "Stok tersedia: ${product.stock} ${product.satuan} (${product.kondisiBarang})
Harga Tier $tier: Rp ${formatRp(defaultPrice)}"
        }
        val etPrice = EditText(this).apply {
            hint = "Harga Jual"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText(defaultPrice.toString())
        }
        val etQty = EditText(this).apply {
            hint = "Jumlah (${product.satuan})"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText("1")
        }
        container.addView(tvInfo)
        container.addView(etPrice)
        container.addView(etQty)

        AlertDialog.Builder(this)
            .setTitle(product.namaObat)
            .setView(container)
            .setPositiveButton("Tambahkan") { _, _ ->
                val price = etPrice.text.toString().toIntOrNull() ?: 0
                val qty = etQty.text.toString().toDoubleOrNull() ?: 0.0
                if (price <= 0 || qty <= 0.0 || qty > product.stock) {
                    Toast.makeText(this, "Harga atau jumlah tidak valid / melebihi stok", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val key = "${product.kdObat}|${product.kondisiBarang}|${product.hargaBeli}"
                val existing = cartItems.find { it.key == key }
                if (existing != null) {
                    existing.qty += qty
                    existing.hargaJual = price
                } else {
                    cartItems.add(
                        CartItem(
                            kdObat = product.kdObat,
                            namaObat = product.namaObat,
                            satuan = product.satuan,
                            condition = product.kondisiBarang,
                            hargaBeli = product.hargaBeli,
                            qty = qty,
                            hargaJual = price
                        )
                    )
                }
                refreshCartUI()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun refreshCartUI() {
        binding.rvCart.adapter = CartAdapter(cartItems) { idx ->
            cartItems.removeAt(idx)
            refreshCartUI()
        }
        recalculateTotals()
    }

    private fun recalculateTotals() {
        val subtotal = cartItems.sumOf { it.lineTotal }
        val discount = (binding.etDiscount.text.toString().toIntOrNull() ?: 0).coerceIn(0, subtotal)
        val total = subtotal - discount

        binding.tvSubtotal.text = "Subtotal: Rp ${formatRp(subtotal)}"
        binding.tvGrandTotal.text = "TOTAL: Rp ${formatRp(total)}"
    }

    private fun saveTransactionAndPrint() {
        val cust = selectedCustomer
        val sls = selectedSales
        if (!contextLocked || cust == null || sls == null || cartItems.isEmpty()) {
            Toast.makeText(this, "Pilih customer, sales, dan minimal 1 barang.", Toast.LENGTH_SHORT).show()
            return
        }

        val subtotal = cartItems.sumOf { it.lineTotal }
        val discount = (binding.etDiscount.text.toString().toIntOrNull() ?: 0).coerceIn(0, subtotal)
        val total = subtotal - discount
        val paid = binding.etPaid.text.toString().toIntOrNull() ?: 0
        val payChoice = binding.spPaymentType.selectedItem.toString()
        val payType = if (payChoice == "CASH" || payChoice == "TRANSFER") payChoice else ""

        if (paid > total) {
            Toast.makeText(this, "Jumlah bayar melebihi total transaksi.", Toast.LENGTH_SHORT).show()
            return
        }
        if (paid > 0 && payType.isEmpty()) {
            Toast.makeText(this, "Pilih metode pembayaran CASH atau TRANSFER.", Toast.LENGTH_SHORT).show()
            return
        }

        val req = SaveSaleRequest(
            userId = currentUser.userId,
            branchId = currentUser.branchId,
            idCustomer = cust.idCustomer,
            idSales = sls.idSales,
            dueDate = binding.etDueDate.text.toString().trim(),
            discount = discount,
            bayar = paid,
            paymentType = payType,
            items = cartItems.toList()
        )

        binding.btnSaveSale.isEnabled = false
        lifecycleScope.launch {
            try {
                val res = session.createApi().saveSale(req)
                if (res.success && res.idTransaksi != null) {
                    val invoiceId = res.idTransaksi
                    lastSavedInvoiceId = invoiceId
                    binding.btnReprintLast.visibility = View.VISIBLE
                    Toast.makeText(this@MainActivity, "Tersimpan: $invoiceId", Toast.LENGTH_LONG).show()

                    cartItems.clear()
                    binding.etDiscount.setText("")
                    binding.etPaid.setText("")
                    refreshCartUI()
                    binding.btnResetContext.performClick()

                    if (binding.cbAutoPrint.isChecked) {
                        fetchAndPrintInvoice(invoiceId)
                    }
                } else {
                    Toast.makeText(this@MainActivity, res.message, Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Gagal menyimpan: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                binding.btnSaveSale.isEnabled = true
            }
        }
    }

    private fun fetchAndPrintInvoice(invoiceId: String) {
        val mac = session.getPrinterMac()
        if (mac.isEmpty()) {
            Toast.makeText(this, "Pilih printer Bluetooth terlebih dahulu lewat tombol Printer BT.", Toast.LENGTH_LONG).show()
            return
        }

        lifecycleScope.launch {
            try {
                val detail = session.createApi().getSaleDetail(invoiceId)
                if (detail.success && detail.header != null && detail.items != null) {
                    val printRes = printer.printReceipt58mm(mac, detail.header, detail.items)
                    printRes.onSuccess {
                        Toast.makeText(this@MainActivity, "Nota $invoiceId berhasil dicetak!", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        Toast.makeText(this@MainActivity, err.message, Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Gagal mengambil data nota: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun setupHistoryControls() {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        binding.etFromDate.setText(today)
        binding.etToDate.setText(today)
        binding.rvHistory.layoutManager = LinearLayoutManager(this)

        binding.btnFilterHistory.setOnClickListener {
            loadHistorySales()
        }
    }

    private fun loadHistorySales() {
        val from = binding.etFromDate.text.toString().trim()
        val to = binding.etToDate.text.toString().trim()
        val cust = binding.etFilterCustomer.text.toString().trim()

        lifecycleScope.launch {
            try {
                val res = session.createApi().getHistorySales(from, to, cust)
                if (res.success) {
                    binding.rvHistory.adapter = HistoryAdapter(
                        items = res.data,
                        onDetail = { item ->
                            val i = Intent(this@MainActivity, SaleDetailActivity::class.java)
                            i.putExtra("id_transaksi", item.idTransaksi)
                            startActivity(i)
                        },
                        onPrint = { item ->
                            fetchAndPrintInvoice(item.idTransaksi)
                        }
                    )
                }
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Gagal memuat riwayat: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun formatRp(n: Int): String = NumberFormat.getInstance(Locale("in", "ID")).format(n)

    inner class ProductAdapter(
        private val list: List<ProductStockItem>,
        private val onAdd: (ProductStockItem) -> Unit
    ) : RecyclerView.Adapter<ProductAdapter.VH>() {
        inner class VH(val b: ItemProductBinding) : RecyclerView.ViewHolder(b.root)
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            VH(ItemProductBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        override fun getItemCount() = list.size
        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = list[position]
            val tier = selectedCustomer?.priceTier ?: 1
            holder.b.tvProdName.text = "${item.namaObat} [${item.kondisiBarang}]"
            holder.b.tvProdInfo.text = "Stok: ${item.stock} ${item.satuan} • Harga: Rp ${formatRp(item.priceForTier(tier))}"
            holder.b.btnAddProd.setOnClickListener { onAdd(item) }
        }
    }

    inner class CartAdapter(
        private val list: List<CartItem>,
        private val onRemove: (Int) -> Unit
    ) : RecyclerView.Adapter<CartAdapter.VH>() {
        inner class VH(val b: ItemCartBinding) : RecyclerView.ViewHolder(b.root)
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            VH(ItemCartBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        override fun getItemCount() = list.size
        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = list[position]
            holder.b.tvCartName.text = "${item.namaObat} (${item.condition})"
            holder.b.tvCartSub.text = "${item.qty} ${item.satuan} x Rp ${formatRp(item.hargaJual)} = Rp ${formatRp(item.lineTotal)}"
            holder.b.btnRemoveCart.setOnClickListener { onRemove(position) }
        }
    }

    inner class HistoryAdapter(
        private val items: List<SaleHistoryItem>,
        private val onDetail: (SaleHistoryItem) -> Unit,
        private val onPrint: (SaleHistoryItem) -> Unit
    ) : RecyclerView.Adapter<HistoryAdapter.VH>() {
        inner class VH(val b: ItemHistoryBinding) : RecyclerView.ViewHolder(b.root)
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            VH(ItemHistoryBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        override fun getItemCount() = items.size
        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.b.tvHistInvoice.text = item.idTransaksi
            holder.b.tvHistDate.text = "${item.tanggal} ${item.jam}"
            holder.b.tvHistCustomer.text = "${item.namaCustomer} (Sales: ${item.namaSales})"
            holder.b.tvHistMoney.text = "Total: Rp ${formatRp(item.jumlah)} | Bayar: Rp ${formatRp(item.bayar)} | Sisa: Rp ${formatRp(item.sisa)}"
            holder.b.btnHistDetail.setOnClickListener { onDetail(item) }
            holder.b.btnHistPrint.setOnClickListener { onPrint(item) }
        }
    }
}
