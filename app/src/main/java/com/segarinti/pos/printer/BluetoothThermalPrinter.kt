package com.segarinti.pos.printer

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import com.segarinti.pos.model.SaleDetailHeader
import com.segarinti.pos.model.SaleDetailLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID

class BluetoothThermalPrinter(private val context: Context) {

    companion object {
        // Standard SPP (Serial Port Profile) UUID untuk Bluetooth Thermal Printer 58mm/80mm
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private const val LINE_WIDTH = 32 // 32 karakter per baris untuk kertas thermal 58mm
    }

    private fun getAdapter(): BluetoothAdapter? {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }

    @SuppressLint("MissingPermission")
    fun getPairedDevices(): List<BluetoothDevice> {
        val adapter = getAdapter() ?: return emptyList()
        if (!adapter.isEnabled) return emptyList()
        return adapter.bondedDevices?.toList() ?: emptyList()
    }

    @SuppressLint("MissingPermission")
    suspend fun printReceipt58mm(
        macAddress: String,
        header: SaleDetailHeader,
        items: List<SaleDetailLine>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        var socket: BluetoothSocket? = null
        var out: OutputStream? = null
        try {
            val adapter = getAdapter() ?: return@withContext Result.failure(Exception("Perangkat tidak mendukung Bluetooth"))
            if (!adapter.isEnabled) return@withContext Result.failure(Exception("Bluetooth belum aktif. Nyalakan Bluetooth terlebih dahulu."))
            if (macAddress.isBlank()) return@withContext Result.failure(Exception("Printer Bluetooth belum dipilih."))

            val device = adapter.getRemoteDevice(macAddress)
            adapter.cancelDiscovery()

            socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
            socket.connect()
            out = socket.outputStream

            val receiptBytes = buildEscPosBytes(header, items)
            out.write(receiptBytes)
            out.flush()
            Thread.sleep(300) // Beri jeda agar buffer printer terkirim tuntas sebelum socket ditutup

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception("Gagal mencetak ke printer Bluetooth: ${e.message}"))
        } finally {
            try { out?.close() } catch (_: Exception) {}
            try { socket?.close() } catch (_: Exception) {}
        }
    }

    private fun buildEscPosBytes(header: SaleDetailHeader, items: List<SaleDetailLine>): ByteArray {
        val buffer = ArrayList<Byte>()
        fun writeBytes(vararg b: Int) { b.forEach { buffer.add(it.toByte()) } }
        fun writeText(text: String) { buffer.addAll(text.toByteArray(Charsets.UTF_8).toList()) }

        // ESC @ : Initialize printer
        writeBytes(0x1B, 0x40)

        // Header Tengah + Bold ("SEGAR INTI" sesuai index.php?page=print)
        writeBytes(0x1B, 0x61, 0x01) // Align Center
        writeBytes(0x1B, 0x45, 0x01) // Bold ON
        writeText(""SEGAR INTI"
")
        writeBytes(0x1B, 0x45, 0x00) // Bold OFF
        writeText("DISTRIBUTOR BUAH IMPOR
")
        writeText(repeatChar('-', LINE_WIDTH) + "
")

        // Info Transaksi (Align Left)
        writeBytes(0x1B, 0x61, 0x00)
        writeText("No  : ${header.idTransaksi}
")
        writeText("Tgl : ${header.tanggal} ${header.jam}
")
        writeText("Cust: ${header.namaCustomer}
")
        writeText("Sls : ${header.namaSales}
")
        writeText(repeatChar('-', LINE_WIDTH) + "
")

        // Daftar Barang
        for (it in items) {
            writeText("${it.namaObat}
")
            val qtyStr = if (it.qty % 1.0 == 0.0) it.qty.toInt().toString() else it.qty.toString()
            val left = "$qtyStr ${it.satuan} x ${formatRp(it.hargaJual)}"
            val right = formatRp(it.total)
            writeText(formatTwoColumns(left, right) + "
")
        }

        writeText(repeatChar('-', LINE_WIDTH) + "
")

        // Ringkasan Total
        writeText(formatTwoColumns("Subtotal", formatRp(header.subtotal)) + "
")
        writeText(formatTwoColumns("Diskon", formatRp(header.discount)) + "
")
        writeBytes(0x1B, 0x45, 0x01) // Bold ON
        writeText(formatTwoColumns("TOTAL", formatRp(header.jumlah)) + "
")
        writeBytes(0x1B, 0x45, 0x00) // Bold OFF
        writeText(formatTwoColumns("Bayar", formatRp(header.bayar)) + "
")
        writeText(formatTwoColumns("Sisa", formatRp(header.sisa)) + "
")
        writeText("Jth Tempo: ${header.tglJthtempo}
")

        writeText(repeatChar('-', LINE_WIDTH) + "
")
        // Footer Tengah
        writeBytes(0x1B, 0x61, 0x01)
        writeText("Terima kasih
")
        writeText("Selamat berbelanja



")

        return buffer.toByteArray()
    }

    private fun formatRp(value: Int): String {
        val nf = NumberFormat.getInstance(Locale("in", "ID"))
        return nf.format(value)
    }

    private fun repeatChar(c: Char, count: Int): String = c.toString().repeat(count)

    private fun formatTwoColumns(left: String, right: String): String {
        val space = LINE_WIDTH - left.length - right.length
        return if (space >= 1) {
            left + " ".repeat(space) + right
        } else {
            val maxLeft = (LINE_WIDTH - right.length - 1).coerceAtLeast(1)
            left.take(maxLeft) + " " + right
        }
    }
}
