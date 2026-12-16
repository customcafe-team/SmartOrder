package com.cafeorder.app.data

import com.cafeorder.app.model.*

/** 백엔드 API 응답 전 폴백용 더미 데이터 및 기본 카테고리/지점 정의. */
object FakeData {
    // DB menus.store_id와 일치시킨 지점 목록
    val branches = listOf(
        Branch("store-hallym", "춘천 한림대점", "강원 춘천시 한림대학길 1", GeoPoint(37.8865, 127.7382)),
        Branch("store-myeongdong", "춘천 명동점", "강원 춘천시 중앙로 10", GeoPoint(37.8795, 127.7279)),
        Branch("store-chuncheon", "춘천 본점", "강원 춘천시 석사로 20", GeoPoint(37.8554, 127.7530)),
    )

    // DB menus.category_id와 일치시킨 카테고리 목록
    val categories = listOf(
        MenuCategory("all", "전체"),
        MenuCategory("coffee", "커피"),
        MenuCategory("latte", "라떼"),
        MenuCategory("ade", "에이드"),
        MenuCategory("bakery", "베이커리"),
    )

    val menus = listOf(
        MenuItem("m1", "coffee", "아메리카노", 4500, "깔끔한 기본 커피", "menu_classic_americano"),
        MenuItem("m2", "coffee", "콜드브루", 5000, "12시간 저온 추출", "menu_smoky_coldbrew"),
        MenuItem("m3", "latte", "카페라떼", 5000, "부드러운 우유 커피", "menu_condensed_milk_latte"),
        MenuItem("m4", "latte", "바닐라라떼", 5500, "달콤한 바닐라 시럽", "menu_vanilla_bean_latte"),
        MenuItem("m5", "ade", "레몬에이드", 5500, "상큼한 레몬", "menu_green_grape_ade"),
        MenuItem("m6", "ade", "자몽에이드", 5800, "쌉싸름한 자몽", "menu_grapefruit_honey_ade"),
        MenuItem("m7", "bakery", "플레인 크루아상", 4200, "바삭한 버터 크루아상", "menu_plain_croissant_berry"),
        MenuItem("m8", "bakery", "소금빵", 3500, "고소한 버터와 소금 풍미", "menu_shio_pan"),
    )

    val me = UserProfile(
        id = "me",
        name = "김사이렌",
        grade = "Green",
        membershipCode = "1234567890",
    )

    val groups = listOf(
        // 내가 대표인 그룹
        Group(
            id = "g1",
            name = "개발팀",
            leaderId = "me",
            members = listOf(
                GroupMember("me", "김사이렌", role = GroupRole.LEADER),
                GroupMember("u2", "박팀원", role = GroupRole.MEMBER),
                GroupMember("u3", "이팀원", role = GroupRole.MEMBER),
            ),
        ),
        // 내가 팀원인 그룹
        Group(
            id = "g2",
            name = "동아리",
            leaderId = "u4",
            members = listOf(
                GroupMember("u4", "최회장", role = GroupRole.LEADER),
                GroupMember("me", "김사이렌", role = GroupRole.MEMBER),
                GroupMember("u5", "정부원", role = GroupRole.MEMBER),
            ),
        ),
    )
}