package com.example.musicroom.core.network

import com.example.musicroom.core.storage.ServerConfig
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response


// Permet de passer l'url configuree a chaque requete du client. L'url peut donc etre modifiee
// et sera prise en compte des la prochaine requete
class BaseUrlInterceptor(
    private val serverConfig: ServerConfig
): Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val req: Request = chain.request()
        val target: HttpUrl = serverConfig.baseUrl
        val url: HttpUrl = req.url.newBuilder()
            .scheme(target.scheme)
            .host(target.host)
            .port(target.port)
            .build()
        return chain.proceed(req.newBuilder().url(url).build())
    }

}