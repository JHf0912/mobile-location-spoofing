package com.snake.mobilespoofing.account

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Binds the auth HTTP client for Hilt. The base URL is the compile-time
 * `BuildConfig.API_BASE_URL` (read from .env; the live server is https://mobile.uhbijn.icu).
 */
@Module
@InstallIn(SingletonComponent::class)
object AccountModule {

    @Provides
    @Singleton
    fun provideAuthApi(): AuthApi = HttpAuthApi()
}
