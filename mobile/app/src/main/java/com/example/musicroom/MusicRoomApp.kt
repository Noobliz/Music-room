package com.example.musicroom

import android.app.Application
import com.example.musicroom.core.network.ApiClient
import com.example.musicroom.core.player.AudioPlayer
import com.example.musicroom.core.realtime.RealtimeClient
import com.example.musicroom.core.session.SessionManager
import com.example.musicroom.core.storage.ServerConfig
import com.example.musicroom.core.storage.SessionStorage
import com.example.musicroom.feature.auth.data.AuthApiService
import com.example.musicroom.feature.auth.data.AuthRepository
import com.example.musicroom.feature.friends.data.FriendsApiService
import com.example.musicroom.feature.friends.data.FriendsRepository
import com.example.musicroom.feature.playlist.data.PlaylistApiService
import com.example.musicroom.feature.playlist.data.PlaylistRepository
import com.example.musicroom.feature.profile.data.ProfileApiService
import com.example.musicroom.feature.profile.data.ProfileRepository
import com.example.musicroom.feature.spaces.data.SpacesApiService
import com.example.musicroom.feature.spaces.data.SpacesRepository
import com.example.musicroom.feature.tracks.data.TracksApiService
import com.example.musicroom.feature.tracks.data.TracksRepository
import okhttp3.OkHttpClient
import retrofit2.Retrofit

class MusicRoomApp: Application() {

    val sessionManager: SessionManager by lazy { SessionManager(SessionStorage(this))}

    val serverConfig: ServerConfig by lazy { ServerConfig(this) }

    val authedClient: OkHttpClient by lazy {
        ApiClient.authenticatedClient(sessionManager)
    }
    val authedRetrofit: Retrofit by lazy {
        ApiClient.authenticatedRetrofit(authedClient)
    }

    val authenticatedApi: AuthApiService by lazy {
        authedRetrofit.create(AuthApiService::class.java)
    }

    val profileApi: ProfileApiService by lazy {
        authedRetrofit.create(ProfileApiService::class.java)
    }

    val friendsApi: FriendsApiService by lazy {
        authedRetrofit.create(FriendsApiService::class.java)
    }

    val tracksApi: TracksApiService by lazy {
        authedRetrofit.create(TracksApiService::class.java)
    }

    val tracksRepository: TracksRepository by lazy {
        TracksRepository(tracksApi, ApiClient.json)
    }

    // One player for the whole app (one track at a time, music goes on across screens).
    // "this" is the Application: a Context that lives as long as the app
    // Never released: it dies with the process, like the other objects created here.
    val audioPlayer: AudioPlayer by lazy { AudioPlayer(this, tracksRepository) }

    val realtimeClient: RealtimeClient by lazy {
        RealtimeClient(authedClient, serverConfig, ApiClient.json) }
    val authRepository: AuthRepository by lazy {
        AuthRepository(ApiClient.authApi, authenticatedApi, ApiClient.json, sessionManager)
    }

    val profileRepository: ProfileRepository by lazy {
        ProfileRepository(profileApi, ApiClient.json, sessionManager)
    }

    val friendsRepository: FriendsRepository by lazy {
        FriendsRepository(friendsApi, ApiClient.json)
    }

    val spacesApi: SpacesApiService by lazy {
        authedRetrofit.create(SpacesApiService::class.java)
    }

    val spacesRepository: SpacesRepository by lazy {
        SpacesRepository(spacesApi, ApiClient.json)
    }

    val playlistApi: PlaylistApiService by lazy {
        authedRetrofit.create(PlaylistApiService::class.java)
    }

    val playlistRepository: PlaylistRepository by lazy {
        PlaylistRepository(playlistApi, ApiClient.json)
    }

    override fun onCreate() {
        super.onCreate()
        ApiClient.serverConfig = serverConfig
    }

}