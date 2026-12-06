package com.nandu.harmonix.di

import com.nandu.harmonix.data.backend.AuthSessionStore
import com.nandu.harmonix.data.backend.DeviceLoginGateway
import com.nandu.harmonix.data.backend.EncryptedAuthSessionStore
import com.nandu.harmonix.data.backend.RenderDeviceLoginGateway
import com.nandu.harmonix.data.backend.SupabaseAuthGateway
import com.nandu.harmonix.data.backend.SupabaseRestAuthGateway
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class BackendModule {

  @Binds
  @Singleton
  abstract fun bindSupabaseAuthGateway(impl: SupabaseRestAuthGateway): SupabaseAuthGateway

  @Binds
  @Singleton
  abstract fun bindAuthSessionStore(impl: EncryptedAuthSessionStore): AuthSessionStore

  @Binds
  @Singleton
  abstract fun bindDeviceLoginGateway(impl: RenderDeviceLoginGateway): DeviceLoginGateway
}
