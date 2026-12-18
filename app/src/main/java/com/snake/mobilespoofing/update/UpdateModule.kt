package com.snake.mobilespoofing.update

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Binds the app-version HTTP client for Hilt (base URL = compile-time `BuildConfig.API_BASE_URL`). */
@Module
@InstallIn(SingletonComponent::class)
object UpdateModule {

    @Provides
    @Singleton
    fun provideAppVersionApi(): AppVersionApi = HttpAppVersionApi()
}
