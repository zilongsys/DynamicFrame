package com.dynamicframe.di

import com.dynamicframe.data.remote.github.GitHubReleasesApi
import com.dynamicframe.data.update.GitHubAppUpdateRepository
import com.dynamicframe.domain.repository.AppUpdateRepository
import com.google.gson.Gson
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/** Actualización desde GitHub Releases: módulo propio (fuente de datos nueva). */
@Module
@InstallIn(SingletonComponent::class)
abstract class UpdateModule {

    @Binds
    @Singleton
    abstract fun bindAppUpdateRepository(impl: GitHubAppUpdateRepository): AppUpdateRepository

    companion object {
        @Provides
        @Singleton
        fun provideGitHubReleasesApi(okHttpClient: OkHttpClient, gson: Gson): GitHubReleasesApi =
            Retrofit.Builder()
                .baseUrl("https://api.github.com/")
                .client(okHttpClient)
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build()
                .create(GitHubReleasesApi::class.java)
    }
}
