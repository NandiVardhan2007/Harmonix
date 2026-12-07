package com.nandu.harmonix.di

import com.nandu.harmonix.data.backend.AuthGateway
import com.nandu.harmonix.data.backend.AuthSessionStore
import com.nandu.harmonix.data.backend.DeviceLoginGateway
import com.nandu.harmonix.data.backend.EncryptedAuthSessionStore
import com.nandu.harmonix.data.backend.FirebaseRestAuthGateway
import com.nandu.harmonix.data.backend.RenderDeviceLoginGateway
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
  abstract fun bindAuthGateway(impl: FirebaseRestAuthGateway): AuthGateway

  @Binds
  @Singleton
  abstract fun bindAuthSessionStore(impl: EncryptedAuthSessionStore): AuthSessionStore

  @Binds
  @Singleton
  abstract fun bindDeviceLoginGateway(impl: RenderDeviceLoginGateway): DeviceLoginGateway
}
