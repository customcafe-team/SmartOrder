package com.cafeorder.app.data

import androidx.compose.runtime.Composable
import com.cafeorder.app.model.GeoPoint

/** iOS 위치 권한 설정 및 실제 기기 검증 전에는 저장된 지점/기본 지점으로 진입한다. */
@Composable
actual fun ObserveBranchLocation(onLocation: (GeoPoint) -> Unit) = Unit
