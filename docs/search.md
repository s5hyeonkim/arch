# 검색

검색은 Meilisearch로 합니다. Firestore가 원본이고, 검색 색인은 함수가 Firestore를 보고 만드는 사본입니다. 앱은 검색 엔진에 직접 묻고, 결과로 받은 글 id로 Firestore의 글을 읽습니다. 기능의 기준은 [`feature-spec.md`](../feature-spec.md)의 "검색" 절입니다.

## 결정

| 항목 | 결정 | 조건 |
| --- | --- | --- |
| 엔진 | Meilisearch | 아래 "시험"을 통과하면 확정. 실패 항목이 있으면 Typesense로 같은 시험 |
| 개발 환경 | 로컬 Docker(`getmeili/meilisearch:v1.56.0`) | 에뮬레이터의 함수가 여기에 쓴다 |
| 운영 | Meilisearch Cloud | 디스크에 색인을 두는 서버라 Cloud Run보다 관리형이 맞다. 비용이 문제면 작은 VM에 직접 운영 |
| 쓰기 | 함수만. 마스터 키는 함수의 비밀값(Secret Manager)에만 | 앱에는 마스터 키를 절대 넣지 않는다 |
| 읽기 | 앱이 직접. 함수가 발급한 tenant token으로 | 사용자 범위(공개, 내 것, 차단)를 토큰 안의 필터로 강제 |

## 시험 (엔진 확정 전)

로컬 Docker에 예시 블록 몇 개를 넣고 확인합니다. 하나라도 안 되면 설계를 고칩니다.

| 확인 | 안 되면 |
| --- | --- |
| "복숭아"로 "복숭아가", "복숭아향이"가 잡힌다 | 한국어 분할이 약하다는 뜻. Typesense나 Elasticsearch(nori)와 비교 |
| `filterableAttributes`의 `v.*` 패턴으로 `v.도수.pct >= 40`이 된다 | 필드를 키마다 선언할 수 없으므로 엔진을 바꿔야 함 |
| 필터 식에 한글 키 이름(`v.도수.pct`)을 그대로 쓸 수 있다 | 검색 문서의 키 이름을 영문 id로 바꿔 저장(아래 "키 이름") |
| tenant token의 필터로 남의 비공개 블록이 안 나온다 | 검색을 함수 경유로 바꿈(비용 증가) |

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

**키 이름.** 시험에서 한글 필드 이름이 필터에 안 되면, 검색 문서에서만 키 이름을 짧은 영문 id로 바꿉니다(`v.k3f9.pct`). 사람별 키 이름과 id의 짝은 `users/{uid}/templates/{keyword}`의 각 키에 `searchId`로 둡니다. 앱은 필터를 만들 때 이 짝으로 바꿉니다.

## 사용자 범위 (tenant token)

앱은 함수 `searchToken`으로 토큰을 받습니다. 토큰 안의 필터는 앱이 바꿀 수 없습니다.

| 색인 | 토큰에 박는 필터 |
| --- | --- |
| blocks_idx | `(listable = true OR ownerId = "나") AND ownerId NOT IN [차단 관계인 사람]` |
| posts_idx | `(listable = true OR authorId = "나") AND authorId NOT IN [차단 관계인 사람]` |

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
| `복숭아` | blocks_idx `q=복숭아`와 posts_idx `q=복숭아`를 한 번에(multi-search) |

**결과 만들기.**

1. blocks_idx 결과의 `postIds`(내 프로필 검색이면 `myPostIds`)와 posts_idx 결과의 `id`를 합쳐 글 id 목록을 만든다. 같은 글은 한 번.
2. 그 글들의 Firestore 문서를 읽는다(이미 가진 것은 캐시).
3. 순서: 명세의 랭킹 점수(팔로우·신선도·반응·키워드)로 정렬한다. 팔로우와 키워드는 사람마다 다르므로 앱이 계산한다. 엔진에서는 `reactionScore`와 `publishedAt`으로 상위 100개까지만 받아 오고, 그 안에서 다시 정렬한다.
4. 20개씩 보여 주고, 더 내리면 다음 묶음을 받는다.

## 작업 순서

검색 색인은 발행된 데이터에서 나오므로, 발행이 먼저입니다.

| 순서 | 작업 | 끝났다는 기준 |
| --- | --- | --- |
| 1 | 엔진 시험 | 위 "시험" 네 줄의 결과를 이 문서에 적고 엔진 확정 |
| 2 | 로그인, `createProfile` | 에뮬레이터에서 가입하고 `users/{uid}`가 생김 |
| 3 | `storage.rules`, `publishPost` | 에뮬레이터에서 글을 발행하면 `posts`, `blocks`, `links`가 생김 |
| 4 | 색인 설정 코드와 다시 채우기 스크립트 | 스크립트로 두 색인이 생기고 설정이 맞음 |
| 5 | `syncSearch` 트리거 | 발행·다시 발행·공개 변경·삭제가 몇 초 안에 색인에 반영 |
| 6 | `searchToken` | 토큰으로 검색하면 남의 비공개와 차단한 사람이 안 나옴 |
| 7 | 앱 질의 파서와 `SearchRepository` | `@시음 #도수 ≥ 40` 같은 질의가 화면에서 결과를 냄 |
| 8 | 지금 뜨는 글(`explore/hot`) | 검색 첫 화면에 나옴. 검색 엔진과 무관하게 Firestore로 |

화면을 먼저 확인하고 싶으면, 7번의 `SearchRepository`를 `core:testing`의 가짜 구현으로 먼저 붙여도 됩니다. 가짜는 메모리 안의 블록과 글을 같은 질의 구조로 거릅니다.
