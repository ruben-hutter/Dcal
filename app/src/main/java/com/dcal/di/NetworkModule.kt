package com.dcal.di

import com.dcal.data.remote.CalDavClient
import com.dcal.data.remote.CredentialStorage
import com.dcal.data.remote.EncryptedCredentialStorage
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import javax.inject.Singleton

/**
 * Provides networking singletons: OkHttpClient (with logging in debug),
 * [CalDavClient], and [CredentialStorage].
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class NetworkModule {

    @Binds
    @Singleton
    abstract fun bindCredentialStorage(impl: EncryptedCredentialStorage): CredentialStorage

    companion object {

        @Provides
        @Singleton
        fun provideOkHttpClient(): OkHttpClient {
            val builder = OkHttpClient.Builder()
                .followRedirects(true)
                .followSslRedirects(true)

            // Verbose HTTP logging in debug builds (handy for CalDAV debugging)
            if (com.dcal.BuildConfig.DEBUG) {
                builder.addInterceptor(
                    HttpLoggingInterceptor().apply {
                        level = HttpLoggingInterceptor.Level.HEADERS
                    },
                )
            }

            return CalDavClient.createOkHttpClient()
        }

        @Provides
        @Singleton
        fun provideCalDavClient(httpClient: OkHttpClient): CalDavClient =
            CalDavClient(httpClient)
    }
}
