package com.nandu.harmonix.data.backend

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface BackendEntryPoint {
  fun authRepository(): AuthRepository

  fun cloudSyncRepository(): HarmonixCloudSyncRepository

  fun deviceLoginRepository(): DeviceLoginRepository

  fun supportRepository(): SupportRepository

  fun socialProfileRepository(): SocialProfileRepository
}
