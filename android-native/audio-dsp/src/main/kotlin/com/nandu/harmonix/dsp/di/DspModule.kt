package com.nandu.harmonix.dsp.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import com.nandu.harmonix.dsp.controller.DspController
import com.nandu.harmonix.dsp.controller.DspControllerImpl
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DspModule {

  @Binds @Singleton abstract fun bindDspController(impl: DspControllerImpl): DspController
}
