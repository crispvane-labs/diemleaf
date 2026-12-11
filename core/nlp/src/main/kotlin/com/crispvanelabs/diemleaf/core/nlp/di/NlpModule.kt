package com.crispvanelabs.diemleaf.core.nlp.di

import com.crispvanelabs.diemleaf.core.nlp.DeterministicNaturalLanguageParser
import com.crispvanelabs.diemleaf.core.nlp.NaturalLanguageParser
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class NlpModule {

    @Binds
    @Singleton
    abstract fun bindNaturalLanguageParser(
        impl: DeterministicNaturalLanguageParser,
    ): NaturalLanguageParser
}
