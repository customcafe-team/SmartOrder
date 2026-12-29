package com.cafeorder.app

import android.content.Context
import android.util.AttributeSet
import android.view.View.MeasureSpec
import android.widget.ScrollView

/** Expanded SDK terms may scroll, but must never push the payment button off screen. */
class TossAgreementScrollView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0,
) : ScrollView(context, attrs, defStyleAttr) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val metrics = resources.displayMetrics
        val screenHeight = resources.configuration.screenHeightDp.takeIf { it > 0 }
            ?.let { it * metrics.density } ?: metrics.heightPixels.toFloat()
        val cap = (screenHeight * 0.32f).toInt().coerceAtLeast(1)
        val mode = MeasureSpec.getMode(heightMeasureSpec)
        val limit = if (mode == MeasureSpec.UNSPECIFIED) cap else minOf(cap, MeasureSpec.getSize(heightMeasureSpec))
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST))
    }
}
