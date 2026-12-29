package com.cafeorder.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.window.ComposeUIViewController
import com.cafeorder.app.data.IosPaymentStore
import com.cafeorder.app.data.LocalIosPaymentStore
import com.cafeorder.app.model.TossPaymentPresenter

fun MainViewController(paymentPresenter: TossPaymentPresenter, paymentStore: IosPaymentStore) =
    ComposeUIViewController {
        CompositionLocalProvider(LocalIosPaymentStore provides paymentStore) {
            App(paymentPresenter = paymentPresenter)
        }
    }
