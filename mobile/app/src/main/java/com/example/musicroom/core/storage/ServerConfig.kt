package com.example.musicroom.core.storage

import android.content.Context
import android.content.SharedPreferences
import com.example.musicroom.BuildConfig
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull



class ServerConfig(context: Context) {

    //    pas besoind de chiffrer donc on utilise sharedpreference normal
    private val prefs: SharedPreferences =
        context.getSharedPreferences("server_prefs", Context.MODE_PRIVATE)

    //    Adresse qui va etre utilisee par l'app, celle choisie ou sinon celle du env
    // httpurl est le type url d'Okgttp, il vérifie que c'est une vraie URL http ou https.
    val baseUrl: HttpUrl
        get() = prefs.getString(KEY_BASE_URL, null)?.let { parse(it) }
            ?: BuildConfig.API_BASE_URL.toHttpUrl()

    //    enregistre l'adresse ou renvoie false si invalide
    fun save(input: String): Boolean {
        val url: HttpUrl = parse(input.trim()) ?: return false
        prefs.edit().putString(KEY_BASE_URL, url.toString()).apply()
        return true
    }

    private fun parse(url: String): HttpUrl? =
        url.toHttpUrlOrNull()?.takeIf { it.isHttps || BuildConfig.DEBUG }

    fun reset() {
        prefs.edit().remove(KEY_BASE_URL).apply()
    }

    companion object {
        private const val KEY_BASE_URL = "base_url"
    }
}