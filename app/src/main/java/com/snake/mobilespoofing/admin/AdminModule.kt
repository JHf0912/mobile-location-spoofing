package com.snake.mobilespoofing.admin

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Binds the admin HTTP client for Hilt (base URL = compile-time `BuildConfig.API_BASE_URL`). */
@Module
@InstallIn(SingletonComponent::class)
object AdminModule {

    @Provides
    @Singleton
    fun provideAdminApi(): AdminApi = HttpAdminApi()
}
