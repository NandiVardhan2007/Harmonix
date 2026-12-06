package com.nandu.harmonix.di

import com.nandu.harmonix.data.source.YouTubeFallback
import com.nandu.harmonix.data.source.YouTubeFallbackImpl
import com.nandu.harmonix.data.auth.AuthSessionStore
import com.nandu.harmonix.data.auth.EncryptedAuthSessionStore
import com.nandu.harmonix.data.auth.SupabaseAuthGateway
import com.nandu.harmonix.data.auth.SupabaseRestAuthGateway
import com.nandu.harmonix.data.auth.DeviceLoginGateway
import com.nandu.harmonix.data.auth.RenderDeviceLoginGateway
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

    @Binds
    @Singleton
    abstract fun bindAuthSessionStore(impl: EncryptedAuthSessionStore): AuthSessionStore

    @Binds
    @Singleton
    abstract fun bindSupabaseAuthGateway(impl: SupabaseRestAuthGateway): SupabaseAuthGateway

    @Binds
    @Singleton
    abstract fun bindDeviceLoginGateway(impl: RenderDeviceLoginGateway): DeviceLoginGateway

}
