package com.nandu.harmonix.di

import com.nandu.harmonix.data.source.YouTubeFallback
import com.nandu.harmonix.data.source.YouTubeFallbackImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Data-layer bindings. Concrete sources/repos use constructor injection; only the
 * [YouTubeFallback] seam needs an explicit binding — the NewPipe-backed
 * [YouTubeFallbackImpl] (Stage 4).
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {

    @Binds
    @Singleton
    abstract fun bindYouTubeFallback(impl: YouTubeFallbackImpl): YouTubeFallback
}
