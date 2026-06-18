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
                .followRedirects(false) // We handle redirects manually in CalDavClient
                .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)

            if (com.dcal.BuildConfig.DEBUG) {
                builder.addInterceptor(
                    HttpLoggingInterceptor().apply {
                        level = HttpLoggingInterceptor.Level.BODY
                    },
                )
            }

            return builder.build()
        }

        @Provides
        @Singleton
        fun provideCalDavClient(httpClient: OkHttpClient): CalDavClient =
            CalDavClient(httpClient)
    }
}
