# 검색

검색은 Meilisearch로 합니다. Firestore가 원본이고, 검색 색인은 함수가 Firestore를 보고 만드는 사본입니다. 앱은 검색 엔진에 직접 묻고, 결과로 받은 글 id로 Firestore의 글을 읽습니다. 기능의 기준은 [`feature-spec.md`](../feature-spec.md)의 "검색" 절입니다.

**지금(검색 엔진을 붙이기 전, 2026-11-06).** 앱은 공개 글을 최근순으로 200개까지 Firestore에서 읽어(블록 칸 포함) 앱 안에서 찾습니다(`observeSearchCorpus`). 예전에는 피드와 같은 목록(최근 14일, 20개)을 훑어서, 그보다 오래된 글은 단어·`@`·`#` 검색에 나오지 않고 큐레이터(아이디)만 나왔습니다. 200개보다 오래된 글은 아직 검색되지 않으며, Meilisearch를 붙이면 이 읽기는 없앱니다.

## 결정

| 항목 | 결정 | 조건 |
| --- | --- | --- |
| 엔진 | Meilisearch | 확정. 아래 "시험 결과" |
| 개발 환경 | 로컬 Docker(`getmeili/meilisearch:v1.56.0`) | 에뮬레이터의 함수가 여기에 쓴다 |
| 운영 | Meilisearch Cloud | 디스크에 색인을 두는 서버라 Cloud Run보다 관리형이 맞다. 비용이 문제면 작은 VM에 직접 운영 |
| 쓰기 | 함수만. 마스터 키는 함수의 비밀값(Secret Manager)에만 | 앱에는 마스터 키를 절대 넣지 않는다 |
| 읽기 | 앱이 직접. 함수가 발급한 tenant token으로 | 사용자 범위(공개, 내 것, 차단)를 토큰 안의 필터로 강제 |

## 시험 결과 (2026-10-30, Meilisearch 1.56.0)

예시 블록 5개(공개 4, 비공개 1)를 넣고 확인했습니다. 네 가지 모두 통과해 Meilisearch로 확정합니다.

| 확인 | 결과 |
| --- | --- |
| 한국어 분할 | 통과. "복숭아"로 "복숭아가 아니라…"(b2), "복숭아향이 나는…"(b3)까지 찾음. "성수"로 "성수동", "그란트"로 "글렌그란트"를 찾음. "복숭아향"은 b3이 맨 위 |
| `v.*` 패턴의 비교 필터 | 통과. `v.도수.pct >= 40`, `v.점수.score5 >= 4`, `v.가격.money_KRW 50000 TO 100000` 모두 맞음 |
| 필터에 한글 키 이름 | 통과. `v.도수.pct`, `v.노즈.items = "복숭아"`를 그대로 씀. 리스트는 항목 전체 일치(`복숭아 잼`은 안 걸림)로 명세와 같음. **키 이름을 영문 id로 바꿀 필요 없음** |
| tenant token 범위 | 통과. 토큰 필터 `(listable = true OR ownerId = 나) AND ownerId NOT IN [차단]`이 앱이 보낸 필터와 AND로 묶임. `OR listable = false`로 우회해도 남의 비공개가 안 나옴. 서명이 틀린 토큰과 검색 토큰으로 쓰기는 403 |

참고한 동작:

- 단어 검색의 기본 `matchingStrategy`는 일부 단어만 맞아도 결과에 넣고 순위를 낮춥니다. "복숭아향"을 치면 "복숭아"만 있는 블록도 아래쪽에 나옵니다. 모든 단어가 맞는 것만 원하면 `"matchingStrategy": "all"`.
- 필터의 리스트 항목 비교는 대소문자와 앞뒤 공백까지 그대로 비교하므로, 저장할 때 명세의 이름 정규화(`Names`)를 거친 값을 넣습니다.

## 구조

```
Firestore (원본)
  posts, blocks, links 변경
      │ 트리거 함수 (syncSearch)
      ▼
Meilisearch
  blocks_idx (문서 하나 = 블록 하나)
  posts_idx  (문서 하나 = 글 하나)
      ▲
      │ /multi-search, tenant token
앱 (core:data SearchRepository)
      │ 결과의 글 id
      ▼
Firestore posts 읽기 → 화면
```

검색 결과에는 글 id와 정렬에 필요한 값만 씁니다. 화면에 그리는 글 내용은 Firestore에서 읽습니다. 그래야 검색 색인이 조금 늦어도 화면에는 최신 내용이 나옵니다.

## 색인

문서 모양은 [db.md](db.md)의 "검색 인덱스 스키마"를 따릅니다. 여기에는 엔진 설정만 적습니다.

**blocks_idx**

| 설정 | 값 |
| --- | --- |
| primaryKey | `id` |
| searchableAttributes | `title`, `keyword`, `keys`, `v.*` (텍스트·리스트 값) |
| filterableAttributes | `keyword`, `ownerId`, `listable`, `keys`, `postIds`, `myPostIds`. 그리고 패턴 `v.*`에 비교 필터 켬 |
| sortableAttributes | `updatedAt` |
| localizedAttributes | 모든 속성 `kor` |

**posts_idx**

| 설정 | 값 |
| --- | --- |
| primaryKey | `id` |
| searchableAttributes | `title`, `body`, `blockKeywords`, `blockTitles`, `blockText`, `keys` |
| filterableAttributes | `authorId`, `listable`, `publishedAt` |
| sortableAttributes | `reactionScore`, `publishedAt` |
| localizedAttributes | 모든 속성 `kor` |

**users_idx**

| 설정 | 값 |
| --- | --- |
| primaryKey | `id` |
| searchableAttributes | `handle`, `name` |
| filterableAttributes | `id`, `active` |
| sortableAttributes | `followerCount` |
| localizedAttributes | `name`만 `kor` |

큐레이터 순서: 엔진에서 `followerCount` 내림차순으로 상위 50명을 받고, 앱이 아이디가 입력과 같은 사람을 맨 위로, 내가 팔로우한 사람을 그다음으로 올립니다.

**키 이름.** 검색 문서의 필드 이름에 사람이 지은 키 이름(한글 포함)을 그대로 씁니다(`v.도수.pct`). 시험에서 필터가 한글 이름을 그대로 받는 것을 확인했습니다. 키 이름은 저장 전에 명세의 이름 정규화를 거칩니다.

## 사용자 범위 (tenant token)

앱은 함수 `searchToken`으로 토큰을 받습니다. 토큰 안의 필터는 앱이 바꿀 수 없습니다.

| 색인 | 토큰에 박는 필터 |
| --- | --- |
| blocks_idx | `(listable = true OR ownerId = "나") AND ownerId NOT IN [차단 관계인 사람]` |
| posts_idx | `(listable = true OR authorId = "나") AND authorId NOT IN [차단 관계인 사람]` |
| users_idx | `active = true AND id NOT IN [차단 관계인 사람]` |

- 토큰은 1시간짜리입니다. 앱은 만료 5분 전이나 검색이 401로 거부되면 다시 받습니다.
- 차단하거나 차단을 풀면 앱이 토큰을 바로 다시 받습니다.
- 토큰은 마스터 키가 아니라 검색 전용 API 키로 서명합니다. 그 키도 함수의 비밀값에만 둡니다.

`searchToken`의 요청·응답은 [api.md](api.md)에 더합니다.

## 동기화 (syncSearch)

트리거 함수가 Firestore 문서를 보고 검색 문서를 **처음부터 다시 계산해 덮어씁니다**. 바뀐 부분만 더하고 빼는 방식은 이벤트가 두 번 오거나 순서가 바뀌면 어긋나므로 쓰지 않습니다.

| 바뀐 것 | 다시 계산할 문서 |
| --- | --- |
| `blocks/{id}` | 그 블록의 blocks_idx 문서. 블록이 지워졌으면 삭제 |
| `links/{id}` | 그 링크의 블록 문서(`postIds`, `myPostIds`)와 그 글 문서(`blockKeywords` 등) |
| `users/{uid}` | 그 사람의 users_idx 문서. 삭제 대기면 `active = false`, 영구 삭제면 지움 |
| `posts/{id}` | 그 글의 posts_idx 문서. 공개가 바뀌었으면 그 글이 링크한 블록 문서들의 `postIds`도 |
| 반응 집계로 `reactionScore`가 바뀜 | 그 글의 posts_idx 문서의 `reactionScore`만 |

- `postIds`는 `links`에서 `blockId == 그 블록`이고 `postListable == true`인 글, `myPostIds`는 주인의 글 전부입니다.
- Meilisearch 쓰기는 비동기 작업입니다. 함수는 작업을 맡기고 끝나며, 실패한 작업은 다음 변경이나 다시 채우기에서 바로잡힙니다.
- 한 블록이 아주 많은 글에 링크되면 `postIds`가 커집니다. [db.md](db.md)의 "수명과 한계"에서 지켜보기로 한 항목입니다.

**다시 채우기.** Firestore 전체를 읽어 두 색인을 처음부터 만드는 스크립트를 둡니다. 색인 설정을 바꿨을 때, 동기화가 어긋났을 때 씁니다.

## 질의

앱의 검색창 글자는 `core:domain`의 순수 Kotlin 파서가 읽어 질의 구조로 바꿉니다. 엔진과 상관없는 부분이라 먼저 만들고 `spec-cases`로 시험할 수 있습니다.

| 입력 | 질의 |
| --- | --- |
| `@시음` | blocks_idx: `keyword = "시음"` |
| `@시음 #노즈` | blocks_idx: `keyword = "시음" AND keys = "노즈"` |
| `@시음` + 필터 `#도수 ≥ 40` | blocks_idx: `keyword = "시음" AND v.도수.pct >= 40` (자료형은 내 양식에서) |
| `복숭아` | blocks_idx, posts_idx, users_idx에 `q=복숭아`를 한 번에(multi-search). users_idx는 맨 위 3명(더 보기는 50명까지) |
| `~jul` (입력 중) | users_idx `q=jul`로 후보 큐레이터 |
| 프로필 안 검색 | `~그 프로필 주인`이 붙은 것과 같다. users_idx는 묻지 않는다. 마이 프로필이면 blocks_idx에서 `myPostIds`를 쓴다 |
| `~julie_kim @시음` | `handles/julie_kim`으로 uid를 찾고, `@시음` 질의의 결과 글 중 `authorId = 그 uid`인 글만. 단어가 있으면 posts_idx에 `authorId = 그 uid` 필터 |

**결과 만들기.**

1. blocks_idx 결과의 `postIds`(내 프로필 검색이면 `myPostIds`)와 posts_idx 결과의 `id`를 합쳐 글 id 목록을 만든다. 같은 글은 한 번.
2. 그 글들의 Firestore 문서를 읽는다(이미 가진 것은 캐시).
3. 순서: 명세의 랭킹 점수(팔로우·신선도·반응·키워드)로 정렬한다. 팔로우와 키워드는 사람마다 다르므로 앱이 계산한다. 엔진에서는 `reactionScore`와 `publishedAt`으로 상위 100개까지만 받아 오고, 그 안에서 다시 정렬한다.
4. 20개씩 보여 주고, 더 내리면 다음 묶음을 받는다.

## 작업 순서

검색 색인은 발행된 데이터에서 나오므로, 발행이 먼저입니다.

| 순서 | 작업 | 끝났다는 기준 |
| --- | --- | --- |
| 1 | 엔진 시험 | 완료(2026-10-30). Meilisearch 확정 |
| 2 | 로그인, `createProfile` | 에뮬레이터에서 가입하고 `users/{uid}`가 생김 |
| 3 | `storage.rules`, `publishPost` | 에뮬레이터에서 글을 발행하면 `posts`, `blocks`, `links`가 생김 |
| 4 | 색인 설정 코드와 다시 채우기 스크립트 | 스크립트로 두 색인이 생기고 설정이 맞음 |
| 5 | `syncSearch` 트리거 | 발행·다시 발행·공개 변경·삭제가 몇 초 안에 색인에 반영 |
| 6 | `searchToken` | 토큰으로 검색하면 남의 비공개와 차단한 사람이 안 나옴 |
| 7 | 앱 질의 파서와 `SearchRepository`(글, 큐레이터) | `@시음 #도수 ≥ 40` 같은 질의가 화면에서 결과를 냄 |
| 8 | 지금 뜨는 글(`explore/hot`) | 검색 첫 화면에 나옴. 검색 엔진과 무관하게 Firestore로 |

화면을 먼저 확인하고 싶으면, 7번의 `SearchRepository`를 `core:testing`의 가짜 구현으로 먼저 붙여도 됩니다. 가짜는 메모리 안의 블록과 글을 같은 질의 구조로 거릅니다.
