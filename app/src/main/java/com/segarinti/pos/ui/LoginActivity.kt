package com.segarinti.pos.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.segarinti.pos.databinding.ActivityLoginBinding
import com.segarinti.pos.model.LoginRequest
import com.segarinti.pos.network.SessionManager
import kotlinx.coroutines.launch

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private lateinit var session: SessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        session = SessionManager(this)
        if (session.getUser() != null) {
            goToMain()
            return
        }

        binding.etServerUrl.setText(session.getBaseUrl())

        binding.btnLogin.setOnClickListener {
            val url = binding.etServerUrl.text.toString().trim()
            val uid = binding.etUserId.text.toString().trim()
            val pwd = binding.etPassword.text.toString()

            if (url.isEmpty() || uid.isEmpty() || pwd.isEmpty()) {
                Toast.makeText(this, "Lengkapi URL Server, ID Pegawai, dan Password", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            session.saveBaseUrl(url)
            doLogin(uid, pwd)
        }
    }

    private fun doLogin(uid: String, pwd: String) {
        binding.progressLogin.visibility = View.VISIBLE
        binding.btnLogin.isEnabled = false

        lifecycleScope.launch {
            try {
                val res = session.createApi().login(LoginRequest(uid, pwd))
                if (res.success && res.user != null) {
                    session.saveUser(res.user)
                    goToMain()
                } else {
                    Toast.makeText(this@LoginActivity, res.message, Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@LoginActivity, "Koneksi gagal: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                binding.progressLogin.visibility = View.GONE
                binding.btnLogin.isEnabled = true
            }
        }
    }

    private fun goToMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
