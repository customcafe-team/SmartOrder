package com.cafeorder.app.model

/** 그룹 가입 시 및 그룹 내 닉네임 수정 시 공통 입력 검사. */
internal fun groupNicknameError(value: String): String? = when {
    value.trim().length < 2 -> "닉네임은 2자 이상 입력해 주세요."
    value.trim().length > 20 -> "닉네임은 20자 이하로 입력해 주세요."
    value.any { it.isISOControl() } -> "닉네임에 줄바꿈이나 제어 문자를 사용할 수 없어요."
    else -> null
}

/** ID 기반으로 분리하여 같은 회원도 그룹마다 별도 닉네임을 갖는다. */
internal fun groupNicknameKey(groupId: String, userId: String): String =
    "group_nickname.${groupId.length}:$groupId.$userId"
