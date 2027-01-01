package com.example.musicroom.core.network

import android.os.Build
import com.example.musicroom.BuildConfig
import okhttp3.Interceptor
import okhttp3.Response

class ClientInfoInterceptor : Interceptor {
    private val device: String = "${Build.MANUFACTURER} ${Build.MODEL}"
        .filter { it in ' '..'~' }
        .trim()
        .take(100)
        .ifEmpty { "unknown" }

    override fun intercept(chain: Interceptor.Chain): Response =
        chain.proceed(
            chain.request().newBuilder()
                .header("X-Client-Platform", "android")
                .header("X-Client-Device", device)
                .header("X-App-Version", BuildConfig.VERSION_NAME)
                .build()
        )
}
