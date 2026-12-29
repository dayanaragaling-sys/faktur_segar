package com.segarinti.pos.network

import android.content.Context
import com.segarinti.pos.model.UserSession
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

class SessionManager(context: Context) {
    private val prefs = context.getSharedPreferences("segar_inti_prefs", Context.MODE_PRIVATE)

    fun saveBaseUrl(url: String) {
        var clean = url.trim()
        if (!clean.endsWith("/")) clean += "/"
        prefs.edit().putString("base_url", clean).apply()
    }

    // Default IP emulator Android Studio ke localhost PC (XAMPP/Laragon)
    fun getBaseUrl(): String =
        prefs.getString("base_url", "http://10.0.2.2/segari11/") ?: "http://10.0.2.2/segari11/"

    fun savePrinterAddress(mac: String, name: String) {
        prefs.edit()
            .putString("printer_mac", mac)
            .putString("printer_name", name)
            .apply()
    }

    fun getPrinterMac(): String = prefs.getString("printer_mac", "") ?: ""
    fun getPrinterName(): String = prefs.getString("printer_name", "Belum dipilih") ?: "Belum dipilih"

    fun saveUser(user: UserSession) {
        prefs.edit()
            .putString("user_id", user.userId)
            .putString("user_name", user.userName)
            .putString("branch_id", user.branchId)
            .putString("branch_name", user.branchName)
            .apply()
    }

    fun getUser(): UserSession? {
        val uid = prefs.getString("user_id", null) ?: return null
        return UserSession(
            userId = uid,
            userName = prefs.getString("user_name", "") ?: "",
            branchId = prefs.getString("branch_id", "") ?: "",
            branchName = prefs.getString("branch_name", "") ?: ""
        )
    }

    fun logout() {
        val url = getBaseUrl()
        val mac = getPrinterMac()
        val pname = getPrinterName()
        prefs.edit().clear().apply()
        saveBaseUrl(url)
        if (mac.isNotEmpty()) savePrinterAddress(mac, pname)
    }

    fun createApi(): SegarIntiApi {
        val logger = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }
        val client = OkHttpClient.Builder()
            .addInterceptor(logger)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()

        return Retrofit.Builder()
            .baseUrl(getBaseUrl())
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(SegarIntiApi::class.java)
    }
}
