package com.devsstream.cafe.payment.di

import com.devsstream.cafe.payment.data.LegacyCardPayment
import com.devsstream.cafe.payment.domain.repository.CardPaymentGateway
import com.devsstream.terminal.LegacyCardTerminal
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object PaymentModule {
    @Provides
    @Singleton
    fun terminal(): LegacyCardTerminal = LegacyCardTerminal()

    @Provides
    @Singleton
    fun legacyCardPayment(terminal: LegacyCardTerminal): LegacyCardPayment = LegacyCardPayment(terminal)

    @Provides
    fun cardPaymentGateway(payment: LegacyCardPayment): CardPaymentGateway = payment
}
