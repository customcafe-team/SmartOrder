# SmartOrder — Supabase 연동 및 DB 설계 협의안

작성 기준: 2026-12-16, PR #2 병합 커밋 `3650ff9` 이후 인증 UI 작업.
이 문서는 프론트엔드 요구사항 초안이다. 실제 DB 또는 API 구현 완료를 뜻하지 않으며 테이블명, 정책, 타입은 두 개발자가 협의 후 확정한다.

## 1. 회원 인증 (이번 PR)

| 항목 | 로그인 | 회원가입 | 저장 위치 / 전달 규칙 (제안) |
|---|---|---|---|
| 이메일 | 필수 | 필수 | Supabase Auth, 앞뒤 공백 제거 |
| 비밀번호 | 필수 | 필수, 최소 8자 | Supabase Auth에만 전달, 원문 저장/로그 금지 |
| 비밀번호 확인 | 없음 | 필수, 비밀번호와 일치 | 앱 입력 검증 전용, 서버 전송/DB 저장 불필요 |
| 닉네임 | 없음 | 필수, trim 후 2~20자 | 가입 metadata `display_name` → `public.profiles.display_name` 제안 |

닉네임은 그룹원 표시용이며 중복 허용을 기본 제안한다. 전화번호, 주소, 생년월일은 현재 가입에 필요하지 않아 제외한다. 8자 비밀번호 규칙과 이메일 확인 정책은 Auth 설정과 합의해야 한다. 현재 UI는 입력 검사만 수행하고 실제 인증 및 가입 처리를 하지 않는다.

### 백엔드 담당자에게 요청

- Supabase Auth 이메일/비밀번호 활성화 및 이메일 확인 여부, 모바일 리다이렉트 정책 결정.
- `public.profiles` 생성 제안: `id uuid` PK 및 `auth.users(id)` FK, `display_name text not null`, `created_at timestamptz`, 선택 `avatar_url text`. 닉네임 길이 서버 검증. 가입 시 프로필 생성 방식(트리거 등) 합의 및 테스트.
- 멤버십 번호/등급은 서버가 발급·관리(프로필의 사용자 수정 가능 항목과 권한 분리). 자동 바코드 표시 설정은 우선 기기 로컬 유지.
- RLS 활성화: 본인 프로필 조회/허용 필드 수정, 같은 그룹 구성원의 닉네임만 필요한 범위에서 조회. `user_metadata`를 관리자·팀장 권한 판단에 사용하지 않음.
- 개발용 Project URL과 publishable key 공유, DB/secret/service_role 비밀번호는 앱 및 GitHub에 포함하지 않음.

## 2. 나머지 화면의 DB 요구사항 (초안)

| 영역 | 테이블 예시 | 프론트가 필요한 데이터 |
|---|---|---|
| 매장 | branches | id, name, address, latitude, longitude, image_url, 영업 상태 |
| 메뉴 | categories, menus, branch_menus | id, category_id, name, description, price, image_url, 지점별 판매 여부 |
| 옵션 | menu_option_groups, menu_option_values | 온도, 사이즈, 추가 옵션, 추가 금액, 선택 조건 |
| 찜 | favorite_menus, favorite_branches | user_id, 대상 id, created_at; 사용자+대상 중복 방지 |
| 장바구니 | 로컬 우선 / cart_items 선택 | branch_id, menu_id, 옵션, 수량; 서버 동기화 여부 협의 |
| 그룹 | groups, group_members | 그룹명, leader_id, 가입 코드 또는 초대 정보, 구성원 id/닉네임 |
| 그룹 주문 회차 | group_order_sessions | group_id, branch_id, status, 시작/마감 시각 |
| 회차별 선택 | group_order_items | session_id, user_id, 메뉴/옵션, 수량, 선택 상태 |
| 최종 주문 | orders, order_items | 주문자, 지점, 회차(개인 주문이면 null), 금액, 상태, 주문 시점의 상품/옵션/가격 스냅샷 |
| 멤버십 | memberships | user_id, membership_code, grade (서버 발급/관리) |

기존 앱의 더미 ID, 화면 상태 및 로컬 저장은 실제 데이터 계약 확정 후 매핑한다. DB ID 타입, 가격 단위(원 정수 제안), nullable 필드, 지점별 가격, 이미지 URL 방식은 합의 필요.

## 3. 그룹 주문 핵심 계약

- 지속되는 그룹과 매 주문 회차를 분리한다. 팀장이 매장을 지정하여 회차를 시작하고 각 회원은 자기 메뉴만 수정할 수 있다.
- 팀장만 주문 확정/취소 가능. 회차 상태는 예시로 collecting → submitted / cancelled. 마감 이후 선택 수정 금지.
- 주문 확정은 서버 함수/RPC 등 신뢰 가능한 서버 측 트랜잭션에서 권한·판매 가능 여부·가격을 검증하고 중복 확정을 방지한다. 실제 결제 여부는 별도 협의한다.
- Realtime 구독 범위는 가입한 그룹/회차로 제한하고 재접속 시 조회로 최신 상태를 복구한다. 초기 버전은 조회 폴링도 가능하다.

## 4. 연동 순서와 확인 기준

1. 이메일 가입 → 프로필 생성 → 이메일 확인(활성화 시) → 로그인 → 본인 프로필 조회 → 로그아웃.
2. 매장/메뉴 조회, 옵션, 찜 등록 및 해제.
3. 개인 주문, 그룹 생성/참여 및 두 계정 주문 선택/확정.
4. RLS 부정 테스트: 다른 회원의 찜, 개인 주문, 다른 그룹의 선택 접근 차단 및 일반 팀원의 확정 차단.

프론트는 실제 Auth 세션 상태, 로딩, 오류 메시지를 후속 연동 PR에서 구현한다. 백엔드는 migration/서버 함수/정책을 GitHub로 공유하고 테스트 계정/데이터와 API 계약을 전달한다. 비밀 키는 저장소에 넣지 않는다.

공식 참고: https://supabase.com/docs/guides/auth/managing-user-data · https://supabase.com/docs/guides/database/postgres/row-level-security · https://supabase.com/docs/reference/kotlin/auth-signup
