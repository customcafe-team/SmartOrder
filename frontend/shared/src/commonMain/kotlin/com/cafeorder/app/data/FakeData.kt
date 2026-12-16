package com.cafeorder.app.data

import com.cafeorder.app.model.*

/** 백엔드 API가 나오기 전까지 쓰는 더미 데이터. API 연동 시 Repository로 교체. */
object FakeData {
    // 위치 기능 시연용 가상 좌표. 실제 매장 좌표는 추후 API에서 받아야 한다.
    val branches = listOf(
        Branch("b1", "춘천 한림대점", "강원 춘천시 한림대학길 1", GeoPoint(37.8865, 127.7382)),
        Branch("b2", "춘천 명동점", "강원 춘천시 중앙로 10", GeoPoint(37.8795, 127.7279)),
        Branch("b3", "춘천 석사점", "강원 춘천시 석사로 20", GeoPoint(37.8554, 127.7530)),
    )

    val categories = listOf(
        MenuCategory("all", "전체"),
        MenuCategory("coffee", "커피"),
        MenuCategory("latte", "라떼"),
        MenuCategory("ade", "에이드"),
        MenuCategory("dessert", "디저트"),
    )

    val menus = listOf(
        MenuItem("m1", "coffee", "아메리카노", 4500, "깔끔한 기본 커피"),
        MenuItem("m2", "coffee", "콜드브루", 5000, "12시간 저온 추출"),
        MenuItem("m3", "latte", "카페라떼", 5000, "부드러운 우유 커피"),
        MenuItem("m4", "latte", "바닐라라떼", 5500, "달콤한 바닐라 시럽"),
        MenuItem("m5", "ade", "레몬에이드", 5500, "상큼한 레몬"),
        MenuItem("m6", "ade", "자몽에이드", 5800, "쌉싸름한 자몽"),
        MenuItem("m7", "dessert", "치즈케이크", 6500, "진한 크림치즈"),
        MenuItem("m8", "dessert", "크로와상", 4000, "버터 풍미"),
    )

    val me = UserProfile(
        id = "me",
        name = "김사이렌",
        grade = "Green",
        membershipCode = "1234567890",
    )

    val groups = listOf(
        // 내가 팀장인 그룹
        Group(
            id = "g1", name = "개발팀", leaderId = "me",
            members = listOf(GroupMember("me", "김사이렌", role = GroupRole.LEADER), GroupMember("u2", "박팀원"), GroupMember("u3", "이팀원")),
        ),
        // 내가 팀원인 그룹
        Group(
            id = "g2", name = "동아리", leaderId = "u4",
            members = listOf(GroupMember("u4", "최회장", role = GroupRole.LEADER), GroupMember("me", "김사이렌"), GroupMember("u5", "정부원")),
        ),
    )
}
