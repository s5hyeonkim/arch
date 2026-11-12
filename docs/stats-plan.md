# 통계 구현 계획 (2026-11-13)

명세: `feature-spec.md` "항목 역할과 그래프 선택 (안)". 이 문서는 **어떻게 만들지**만 적는다. 정한 것이 바뀌면 명세를 먼저 고친다.

## 원칙

| 원칙 | 내용 |
|---|---|
| 계산은 도메인에 | 역할 판단, 구간 나누기, 누적, 상대도수, 더 볼 통계는 모두 `core/domain`의 순수 Kotlin. 기기 없이 테스트한다 |
| 화면은 그리기만 | `StatsScreen`은 도메인이 준 **카드 계획**(`CardSpec` 목록)을 받아 그린다. 지금처럼 화면 안에서 카드를 고르지 않는다 |
| 저장은 설정 하나 | 사용자가 고친 역할·그래프·이름 묶기는 `users/{uid}/settings/statsPrefs` 한 문서(종류 색·묶음 이름과 같은 방식) |
| 기존 화면 유지 | 단계마다 지금 통계(같은 기록, 타이틀 비교, 하위 기록 지출)가 그대로 나오는지 확인한다 |
| 숫자는 코드가 | AI를 쓰지 않는다. 통화는 환산하지 않고 통화마다 따로 |

## 정한 것 (2026-11-13)

| 질문 | 정함 |
|---|---|
| 주의 시작 | 월요일. 시간대는 기기 기준 |
| 새로움 비교 기준 | 고른 기간 **이전 전체** 기록에 한 번도 없던 값이면 "처음" |
| 목표 대비 범위 | 목표 값이 있는 기록(또는 상위)의 **하위 기록**만. 같은 통화의 더하는 값 누적 |
| 재방문 기준 | 같은 기록(같은 종류·타이틀, 띄어쓰기·대소문자 무시). 장소 이름 같음은 나중에 |
| 점수 분포 구간 | 만점 5·6이면 1점씩, 10이면 2점씩, 100이면 20점씩 |
| 가성비 "좋은 칸" | 싸고(왼쪽) 점수 높은(위) 칸을 옅은 하늘색으로 |
| 구간 단위 | 기간 1개월 이하 일, 3개월 이하 주, 1년 이하 월, 그보다 길면 분기 |
| 상대도수 기준 | 언급 중 %(리스트 항목은 값 하나하나를 한 번씩 세어 합 100%). 기록 5개 미만이면 횟수로 |

## 1. 도메인 (`core/domain/src/main/java/com/arch/sns/core/domain/graph/stats/`)

| 파일 | 내용 |
|---|---|
| `FieldRole.kt` | `enum Role { Sum, Average, Divisor, Count, Place, Goal, None }`, 근거 `enum RoleSource { User, Preset, Type, Name, Shape }`. 항목 식별 `FieldKey(keyword, key, unit)`: 통화가 다르면 다른 항목. `RoleGuess(role, source)`, `source`가 Name·Shape이면 "추정" |
| `RoleRules.kt` | `infer(fieldKey, kind, values, prefs, preset)`: 사용자 → 종류 틀 → 자료형 → 이름 사전 → 값 모양. 이름 사전(예산·목표·계획 → Goal을 가격보다 먼저, 가격·비용·요금·…비·…료·거리·시간 → Sum, 점수·평점·별점 → Average, 박·인원·명 → Divisor, 메뉴·태그·동행 → Count)과 동의어 표(평점=별점=점수, 가격=금액)를 여기 둔다 |
| `Buckets.kt` | `unitFor(range)`, `bucketize(records, range, unit, zone)` → 구간 목록(빈 구간 포함, 시작·끝 시각) |
| `Series.kt` | `cumulative`, `movingAverage(window)`, `relativeFrequency`(언급 중 %), `frequencyLines`(위 4개 + 그 밖, 빈 구간은 `null`로 끊김, 기록 2개 미만 구간 표시), `cumulativeFrequencyBars`, `periodFrequencyBars`, `distribution(scoreMax)` |
| `MoreStats.kt` | `perUnit`(더하는 값 ÷ 나누는 값, 0·없음 제외), `revisits`(횟수 순 5위, 평균 간격, 평균 내는 값 첫→최근), `valueMap`(점 x·y·크기, 평균선, 칸), `preference`(자주 고른 값 TOP 5와 그 평균 값, 구간마다 처음/익숙 비율, 기준 = 타이틀 또는 세는 값), `groupAverage`(세는 값의 값마다 평균 내는 값, 리스트면 값마다 나눠 받음), `regionShare`(시·도/구·군 상대도수, 처음 간 지역), `notes`(긴 글자 항목 날짜순), `goalProgress`(목표, 누적 꺾은선, %, 남음/넘음, 기간이 있으면 오늘 선과 예상 도착) |
| `StatsPlan.kt` | `plan(records, all, scope, prefs) → List<CardSpec>`: 역할로 어떤 카드를 어떤 그래프로 어떤 순서로 낼지. 조건이 안 맞는 카드는 뺀다. `CardSpec`은 종류(sealed class)와 그릴 데이터 |
| `StatsPrefs.kt` | `roles`, `charts`, `merges` 지도. 키 인코딩 `종류|항목|단위`(`|`는 `||`로 이스케이프) |

기존 `StatsPage`·`RecordStats`는 지우지 않고, 새 계산이 같은 결과를 내는지 테스트로 맞춘 뒤 화면에서 옮겨 쓴다.

## 2. 저장

| 곳 | 할 일 |
|---|---|
| Firestore | `users/{uid}/settings/statsPrefs {roles, charts, merges, updatedAt}`. 규칙: 본인만, `exactKeys`, 지도마다 500개까지, 값은 정해진 글자(역할·그래프 이름) |
| 규칙 테스트 | `rules-test`에 본인만·키 고정·크기 테스트 |
| 로컬 모드 | `LocalGraphPersistence` State에 `statsPrefs` (groupNames처럼) |
| 저장소 | `GraphRepository.observeStatsPrefs()`, `setStatsPrefs(...)`. Firestore·로컬 두 구현 |
| 문서 | `docs/db.md` 한 줄 |

## 3. 화면 (`feature/graph`)

| 작업 | 내용 |
|---|---|
| 그래프 부품 (`StatsCharts.kt` 새 파일) | `MultiLineChart`(여러 선, 빈 구간 끊기, 점선 겹치기, 선 끝 이름), `StackedBars`(누적·100%), `ScatterQuadrant`, `DistributionBars`. 누르면 가까운 점·막대의 값을 말풍선으로 |
| 카드 머리 | 오른쪽 그래프 칩 `[막대 ▾]`(그 역할 목록만, 드롭다운), 역할이 추정이면 흐린 "더하는 값으로 봤어요 · 바꾸기"(누르면 역할 다섯 개) |
| 색 | 값마다 5색 + 회색 "그 밖". 꺾은선과 쌓인 막대에서 같은 값은 같은 색. 브랜드 색(`ArchColors`)과 어울리게 |
| 성능 | 계산은 `remember(기록, 기간, 지역, 설정)`. 기록 2천 개가 넘으면 `produceState`로 백그라운드 |
| 이름 묶기 | 통계 맨 위 한 줄 "평점·별점을 하나로 볼까요? [묶기] [아니요]" |

## 4. 단계 (단계마다 Mac 빌드 → 커밋)

| 단계 | 내용 | 크기 | 확인 |
|---|---|---|---|
| M1 | 역할 규칙 + 이름 사전 + 테스트 | 작음 | 도메인 테스트 |
| M2 | 구간·누적·상대도수·빈도·분포 계산 + 테스트 | 중간 | 도메인 테스트 |
| M3 | 그래프 부품 | 중간 | 시안으로 먼저 본 뒤 빌드 |
| M4 | `StatsScreen`을 카드 계획으로 다시 짜기(지금 카드 유지) + 그래프 칩 | 큼 | 지금 통계가 그대로 나오는지 |
| M5 | 더 볼 통계: 단위당 값 → 단골과 재방문 → 값별 평균 → 가성비 지도 → 선호도 → 지역 분포 → 목표 대비, 감상 모아 보기 | 중간 | 예시 데이터로 하나씩 |
| M6 | `statsPrefs` 저장, 칩 저장, 규칙·테스트, 로컬 모드 | 중간 | 규칙 테스트 + 껐다 켜기 |
| M7 | 이름 묶기 제안 | 작음 | |

## 5. 테스트할 경우

| 묶음 | 경우 |
|---|---|
| 역할 | 자료형만 / 이름만 / 값 모양만 / 사용자가 고친 것이 가장 먼저 / "숙박 예산"은 Goal / 처음 보는 이름 |
| 구간 | 빈 구간, 기간 경계(자정, 월요일), 하루짜리 기간 |
| 상대도수 | 리스트 항목 합 100%, 기록 5개 미만이면 횟수 |
| 빈도 꺾은선 | 위 4개 + 그 밖, 빈 구간 끊김, 구간 2개 미만이면 못 고름 |
| 단위당 값 | 나누는 값 0·없음 제외, 하위 기록에서 찾기 |
| 재방문 | 1번만 간 곳 제외, 간격 평균, 점수 변화 방향 |
| 가성비 지도 | 타이틀 3개 미만이면 카드 없음, 통화 섞임 |
| 선호도 | 기간 이전 기록에 있던 값은 익숙함, TOP 5 평균 값 |
| 값별 평균 | 리스트 값(캐스트)마다 그 회차 별점, 2번 미만 흐리게 |
| 목표 대비 | 넘음, 통화 다름, 기간 있음/없음 |

## 6. 예시 데이터

`functions/src/sample.ts`에 맛집 기록을 두세 개 더(가격·점수가 서로 다르게, 한 곳은 재방문) 넣고, 여행 "2025 서울"에 목표 값 `숙박 예산 ₩300,000`을 넣어 새 통계가 처음부터 보이게 한다(서버 테스트 갱신).
