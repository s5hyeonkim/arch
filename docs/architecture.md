# arch 구조 설계

2026-10-28 작성, 2026-11-09 갱신

## 개요

블록을 글에서 떼어 독립 개체로 만들고, 글과 블록을 링크 문서로 잇는 구조로 바꿉니다. 지금 코드는 블록이 `Post.blocks` 안에 들어 있어서, 명세의 링크·다시 발행·공개 규칙이 성립하지 않습니다.

이 설계는 네 가지 원칙을 따릅니다.

1. **블록은 독립 개체다.** 주인, 키워드, 타이틀, 칸, 공개를 블록이 직접 가진다.
2. **링크는 다리다.** 글은 블록을 복사하지 않고, 링크 문서가 글과 블록을 잇는다.
3. **규칙은 도메인에 있다.** 발행, 링크, 공개 승격, 삭제 연쇄, 검증은 저장 방식과 무관한 순수 Kotlin 코드다.
4. **신뢰가 필요한 쓰기는 서버가 한다.** 인덱스 줄, 수 집계, 연쇄 삭제, 유일성은 Cloud Functions와 보안 규칙이 지킨다.

기준 문서는 저장소의 `feature-spec.md`입니다.

**이름 (2026-11-10).** 화면 글자는 "기록", 코드·서버·DB·문서의 개념 이름은 "블록"(`block`, `blocks`).

**방향 전환 (2026-11-09).** SNS는 부가 기능으로 두고, 블록끼리 이어지는 메모를 메인으로 삼습니다. 앱의 첫 화면은 **연결 화면**(내 블록을 은하, 키워드 구름, 보어 껍질로 그리고, 블록을 누르면 원자 보기)이고 하단 바가 없습니다. 상단 바 오른쪽 피드 버튼으로 SNS 쪽(피드, 검색, 마이 프로필, 하단 바)에 들어갑니다. 블록 사이의 관계는 상위 자료형(`#여행:상위`, 부모 하나, 순환 금지)과 블록 자료형 칸(한 칸에 10개까지)뿐이고, 글(장)과 복사는 연결 화면에서 다루지 않습니다. 명세의 "연결과 흐름" 절, 화면 탭의 "연결 화면"을 따릅니다.

## 목표 도메인 모델

글(`Post`), 블록(`Block`), 링크(`Link`), 양식(`Template`)을 네 개의 독립 개체로 두고, 자료형과 값은 sealed 타입으로 묶습니다. 화면에만 필요한 값(좋아요 여부, 작성자 이름)은 `PostView`로 따로 모읍니다.

```kotlin
@JvmInline value class UserId(val value: String)   // PostId, BlockId도 같은 모양

enum class Visibility { Public, Private }
enum class Moderation { Normal, UnderReview, Removed }

enum class CurrencyCode(val minorDigits: Int) { KRW(0), JPY(0), USD(2), EUR(2), CNY(2) }

sealed interface FieldType {
    data object Text : FieldType
    data object Items : FieldType          // 리스트
    data object Percent : FieldType
    data object Number : FieldType
    data class Score(val max: Int) : FieldType
    data class Currency(val code: CurrencyCode) : FieldType
    data class Table(val rows: Int, val cols: Int) : FieldType  // rows == 2 || cols == 2
}

sealed interface FieldValue {
    data object Empty : FieldValue
    data class Text(val value: String) : FieldValue
    data class Items(val items: List<String>) : FieldValue
    data class Percent(val value: Double) : FieldValue
    data class Number(val value: Double) : FieldValue
    data class Score(val value: Double) : FieldValue
    data class Money(val minor: Long) : FieldValue       // 최소 단위 정수
    data class Pairs(val pairs: List<Pair<String, String>>) : FieldValue
}

data class Field(val key: String, val type: FieldType, val value: FieldValue)

data class Block(
    val id: BlockId,
    val ownerId: UserId,
    val keyword: String,          // 정규화된 이름
    val title: String,
    val fields: List<Field>,
    val visibility: Visibility,
    val moderation: Moderation,
    val originPostId: PostId?,    // 처음 발행한 글. 글이 지워지면 null
    val version: Int,             // 다시 발행할 때마다 +1
    val updatedAt: Instant,
    val archiveNo: Int? = null,   // 키워드별 아카이브 번호
)

sealed interface Frame {
    data class Photo(val storagePath: String) : Frame
    data class BlockRef(val blockId: BlockId) : Frame
}

data class Post(
    val id: PostId,
    val authorId: UserId,
    val title: String,
    val body: String,
    val frames: List<Frame>,      // 장 줄의 순서는 여기에만 있다
    val visibility: Visibility,
    val moderation: Moderation,
    val publishedAt: Instant,
    val updatedAt: Instant,
)

data class Link(
    val postId: PostId,
    val blockId: BlockId,
    val publishedHere: Boolean,   // 이 글에서 발행한 블록인가
)

data class Template(
    val ownerId: UserId,
    val keyword: String,
    val fields: List<Pair<String, FieldType>>,
)

data class IndexRow(
    val blockId: BlockId,
    val ownerId: UserId,
    val keyword: String,
    val key: String,              // 테이블은 "정보.a", 통화는 "가격.KRW"
    val type: FieldType,
    val value: FieldValue,
)
```

장 줄의 순서는 `Post.frames` 한 곳에만 둡니다. `Link`는 "이 블록을 링크한 글"을 찾기 위한 역방향 기록이라 순서를 갖지 않습니다.

| 지금 | 바뀜 | 이유 |
| --- | --- | --- |
| `Post.blocks: List<NoteBlock>` | `Block` 독립 + `Link` | 다시 발행·공개·삭제가 모든 링크에 퍼져야 한다. **진행(2026-11-10)**: local SoT는 `SocialSnapshot.blocks`+`links`(+장 `blockId`). Firestore는 `PostBlockRef`로 조립. SNS는 `NoteBlock` 투영. `StoredPost.blocks`는 예전 저장 폴백만 |
| `NoteBlock`에 주인·타이틀 없음 | `ownerId`, `title`, `originPostId`, `version` | 유일성, 글 삭제 연쇄, 재검사. local 인덱스는 `ownerId`를 글 작성자로 채움 |
| `LinkBlock(id, keyword, name)` | 없앨, `Block`으로 통합 | 같은 개체의 두 벌 |
| `FieldForm` + 빈 칸 4개, `FieldKind.Link` | `FieldType` sealed, `Link` 없음 | 크기를 타입이 강제, 명세에서 빠진 자료형 제거 |
| 값이 전부 `String` | `FieldValue` sealed, 통화는 `Long` | 검증·필터·인덱스를 타입으로, 소수 오차 없음 |
| `NoteFrame(photoKey?, blockId?)` | `Frame` sealed | 둘 중 하나만 차는 것을 타입이 보장. **진행(2026-11-10)**: local `StoredPost.frames`는 domain `Frame`(사진 캡션 포함). SNS UI는 `toNoteFrames()` 투영 |
| `Post`, `Note`, `StoredPost` 세 벌 | `Post` 하나 + 화면용 `PostView` | 모델 중복 제거. **진행(2026-11-12)**: domain `Post`+`PostView`+data `PostRead`/`ProfileRead`. 상세·피드·검색·담기·프로필 읽기는 `observe*Read`. 검색 매칭은 `SearchablePost`(+`searchPostReads`). 피드 카드·일부 Compose는 당분간 model `Post`. visibility·moderation은 `StatusMapping` |
| `Post.rank`, `likedByMe` | 없앰, `PostView`에서 계산 | 랭킹은 보는 사람마다 다르다. local은 `PostView.rank`·반응 수를 뷰에만 둠 |
| `Profile.posts` 전체 | 프로필과 글 목록 페이징 분리 | 끝없이 커지지 않게. **진행(2026-11-12)**: 화면은 `ProfileRead.posts: List<PostRead>`. model `Profile`은 `asModelProfile` 투영 |
| `tags`, `publishPost(body, tags)`, `MAX_LENGTH = 280` | 없앰. 댓글은 `Limits.COMMENT`(500) | 예전 단문 SNS의 흔적(2026-11-10) |

키워드와 키 이름은 저장 전에 정규화합니다. 앞뒤 공백을 지우고, 유니코드 NFC로 맞추고, 영문은 소문자로 바꿉니다.

## Firestore 컬렉션 구조

글, 블록, 링크는 앱이 직접 쓰지 않고 서버 함수(callable) 하나가 한 트랜잭션으로 씁니다. 좋아요, 댓글, 담기, 팔로우처럼 혼자 끝나는 쓰기만 앱이 보안 규칙 아래에서 직접 합니다.

필드의 타입과 전체 목록은 [db.md](db.md)가 기준입니다. 아래 표는 요약입니다.

| 경로 | 주요 필드 | 쓰는 쪽 |
| --- | --- | --- |
| `users/{uid}` | name, handle, photoPath, bio, followerCount, followingCount, publicPostCount | 본인(프로필), 함수(수) |
| `users/{uid}/private/meta` | allPostCount, recentSearches(20개), 알림 설정, deleteRequestedAt | 본인, 함수 |
| `users/{uid}/settings/keywordColors` | colors{종류: 0~9}, updatedAt | 본인(꾸밈. 종류 500개까지) |
| `users/{uid}/templates/{keyword}` | fields[{key, type}] | 본인 |
| `users/{uid}/bookmarks/{postId}` | postId, postAuthorId, savedAt | 본인 |
| `users/{uid}/notifications/{id}` | kind, actorIds, actorCount, targetPostId, targetBlockId, read, createdAt, updatedAt | 함수 |
| `handles/{handle}` | uid, reservedAt | 함수(예약) |
| `posts/{postId}` | authorId, author 요약, title, body, frames[], keywords, visibility, moderation, listable, publishedAt, updatedAt, likeCount, commentCount, bookmarkCount, reactionScore | 함수 |
| `posts/{postId}/likes/{uid}` | uid, createdAt | 본인 |
| `posts/{postId}/comments/{id}` | authorId, body, createdAt | 본인 |
| `blocks/{blockId}` | ownerId, keyword, title, titleKey, fields[], visibility, moderation, listable, originPostId, version, ownerViewLinkCount, foreignLinkCount | 함수 |
| `blocks/{blockId}/versions/{v}` | 이전 내용(최근 5판) | 함수 |
| `blockNames/{uid_keyword_title}` | blockId | 함수(예약) |
| `links/{postId_blockId}` | postId, blockId, postAuthorId, blockOwnerId, publishedHere, postListable | 함수 |
| `follows/{a_b}` | followerId, followeeId, createdAt | 본인 |
| `blockings/{a_b}` | blockerId, blockedId, createdAt | 함수(`blockUser`) |
| `reports/{id}` | reporterId, target, reason, note, createdAt, ai, status, handlerId, appeal | 신고자(생성), 함수·운영자 |

사진은 Cloud Storage의 `users/{uid}/posts/{postId}/{n}.jpg`에 두고, 글에는 경로만 적습니다. 임시글은 하나뿐이고 기기를 넘나들 필요가 없으므로 Room에 둡니다.

**보안 규칙 요점**

- `posts`와 `blocks`는 `listable == true`이거나 본인일 때만 읽는다(`listable`은 공개, `normal`, 삭제 유예 아님을 함수가 합친 값). 앱의 직접 쓰기는 막는다.
- `links`와 `handles`, `blockNames`, `reports`의 수정은 함수만 한다.
- 좋아요·댓글·팔로우·담기·내 양식·종류 색(`settings/keywordColors`)은 문서 id나 필드의 uid가 본인일 때만 쓴다. 상대와 차단 관계면(`blockings` 문서가 있으면) 거부한다.
- 차단한 사람의 글을 목록에서 빼는 일은 규칙으로 다 막을 수 없다. 피드와 검색은 서버가 걸러 주고, 프로필과 댓글은 앱이 걸러 준다.

**유일성.** Firestore에는 유일 제약이 없으므로, 아이디는 `handles/{handle}`, 키워드와 타이틀 조합은 `blockNames/{uid_keyword_title}` 예약 문서를 같은 트랜잭션에서 만들고 지웁니다. 타이틀을 바꿀 때는 새 예약을 만들고 예전 예약을 지웁니다.

**복사해 두는 값.** 피드 카드마다 블록 문서를 따로 읽지 않도록, `posts.frames[]`의 블록 장에 요약(키워드, 타이틀, 앞의 세 칸, visibility, moderation, version)을 함께 적습니다. 다시 발행·공개 변경·삭제가 일어나면 함수가 `links`를 따라 그 블록을 링크한 모든 글의 요약을 고칩니다. "볼 수 없는 블록" 표시도 이 요약의 visibility로 그립니다. 작성자 이름과 사진도 같은 방식으로 복사하고, 프로필을 고치면 함수가 갱신합니다.

필드 타입, 인덱스, 쓰기 흐름까지의 자세한 설계는 [db.md](db.md)에 있습니다.

## 검색 엔진

> 엔진 결정, 색인 설정, 동기화, 질의는 [search.md](search.md)에 있습니다.

명세의 검색은 Firestore만으로 만들 수 없으므로, 별도 검색 엔진을 두고 함수가 글과 블록을 넣는 구조를 권합니다.

Firestore가 못 하는 것은 세 가지입니다.

- 제목·본문·값에 단어가 **포함**되는지 찾는 전문 검색. 한국어 부분 일치도 없다.
- 한 블록의 여러 칸에 걸친 조건(`#도수 ≥ 40` 그리고 `#점수 ≥ 4` 그리고 `#노즈에 복숭아`). 범위 조건이 여러 필드에 걸리면 쿼리 하나로 안 된다.
- 글 점수 순서와 필터를 함께 쓰는 정렬.

**인덱스 문서 모양.** 명세의 "인덱스 줄"(`시음 / 가격.KRW / 18000`)을 한 줄씩 저장하지 않고, 블록 하나를 문서 하나로 펼쳐 넣습니다. 필드 이름에 자료형을 붙이면, 내 양식의 자료형으로 필터를 만들 때 자료형이 다른 값은 저절로 빠집니다.

```json
// blocks_idx 문서 하나 = 블록 하나
{
  "id": "blk_9f2",
  "ownerId": "u_julie",
  "keyword": "시음",
  "title": "글렌그란트 15년",
  "keys": ["바틀명", "노즈", "도수", "점수", "정보"],
  "v.바틀명.text": "글렌그란트 15년",
  "v.노즈.items": ["복숭아", "자두", "사과"],
  "v.도수.pct": 40,
  "v.점수.score5": 4.5,
  "v.가격.money_KRW": 18000,
  "v.정보.pairs": ["a=1", "b=2"],
  "postIds": ["pst_1", "pst_7"],      // 이 블록을 발행·링크한 공개 글
  "myPostIds": ["pst_1", "pst_3", "pst_7"], // 주인의 비공개 글까지
  "listable": true
}
```

글은 `posts_idx`에 따로 넣습니다. 제목, 본문, 링크한 블록들의 키워드·타이틀·값·키 이름, 작성자, reactionScore, publishedAt을 담습니다. 큐레이터는 `users_idx`에 넣습니다. 필드 목록은 [db.md](db.md)의 "검색 인덱스 스키마"가 기준입니다.

**조회 흐름.**

1. 단어 검색은 `posts_idx`를 검색해 글을 reactionScore순으로 받는다.
2. `@시음`과 필터는 `blocks_idx`에서 `keyword = 시음`과 각 칸 조건을 한 번에 걸어 블록을 찾고, 그 `postIds`를 모아 글을 가져온다.
3. 앱이 개인 점수(팔로우, 키워드)를 더해 다시 줄 세운다.

**엔진.** Meilisearch로 확정했습니다(2026년 10월 30일). 한국어 형태소, `v.*` 패턴의 비교 필터, 한글 키 이름 필터, tenant token 범위를 로컬 시험으로 확인했습니다. 결과와 색인 설정은 [search.md](search.md)에 있습니다.

명세의 "인덱스 줄"은 의미는 그대로이고 저장 모양만 바뀝니다. 명세의 "조회" 절은 이 모양에 맞춰 고쳤습니다.

## Cloud Functions 범위

글·블록·링크를 바꾸는 일은 모두 함수가 하고, 앱은 그 함수를 부릅니다. 알림·신고뿐 아니라 발행과 삭제 같은 핵심 쓰기도 함수의 일입니다.

| 함수 | 불리는 때 | 하는 일 |
| --- | --- | --- |
| `publishPost` | 앱 호출 | 검증, 새 블록 생성과 `blockNames` 예약, 링크 줄 다시 쓰기, 비공개 블록의 공개 승격, 양식 갱신(가장 최근 블록), 글 저장. 글 수정(다시 발행)도 같다 |
| `republishBlock` | 앱 호출(마이 프로필) | version +1, 이전 판을 `versions`에 보관, 링크한 글의 요약 갱신. 신고 이력이 있으면 다시 검사 |
| `setBlockVisibility`, `deleteBlock` | 앱 호출 | 링크한 남의 글 수 돌려주기(확인용), 요약·링크 줄·예약 정리, 알림 |
| `deletePost` | 앱 호출 | 그 글에만 링크된 내 블록 목록 돌려주기(확인용), 글·링크 줄·그 블록들 삭제 |
| `updateProfile` | 앱 호출 | 아이디 예약 교체(30일 제한), 글에 복사한 작성자 요약 갱신 |
| `requestAccountDeletion` | 앱 호출 | 모든 글·블록 숨김, 삭제 예정일 기록 |
| 반응 집계 | likes·comments·bookmarks 쓰기 | 수 갱신, reactionScore 갱신, 알림(담기 제외). 댓글이 생기면 그 댓글을 글의 `lastComment`로, 지워지거나 숨겨지면 남은 것 중 가장 최근 것으로 다시 씀(없으면 지움) |
| 팔로우 집계 | follows 쓰기 | 양쪽 수 갱신, 알림 |
| `blockUser`, `unblockUser` | 앱 호출 | 차단 문서 만들기·지우기. 차단할 때 양쪽 팔로우를 함께 지운다(상대의 팔로우 문서는 앱이 지울 수 없으므로 함수가 한다) |
| `restoreAccount` | 앱 호출 | 삭제 유예 30일 안에 다시 로그인하면 숨김을 되돌림 |
| `appealReport` | 앱 호출 | 숨겨진 내 글·블록·댓글·프로필에 이의 한 번 |
| 검색 동기화 | posts·blocks 쓰기 | `posts_idx`, `blocks_idx` 갱신. 비공개·숨김이면 뺀다 |
| 신고 판단 | reports 생성 | 텍스트를 AI에 보내 심각도 판단, 숨김·대기열·기각 |
| 지금 뜨는 글 | 1시간마다 | 최근 7일 `listable` 글을 읽어 반응 점수 상위 20개를 `explore/hot` 문서 하나로 씀. 앱은 문서 하나만 읽음 |
| 매일 정리 | 하루 한 번 | 30일 지난 계정 영구 삭제, 90일 지난 알림과 30일 지난 최근 검색 삭제 |

신선도는 발행 시각만으로 계산되므로 서버에 저장하지 않고 앱이 읽을 때 계산합니다. reactionScore에는 반응 점수만 담습니다.

**규칙이 두 곳에 생기는 문제.** 함수는 보통 TypeScript로 쓰고 앱 도메인은 Kotlin이라, 값 검증·문법 규칙·발행 규칙이 두 벌 생깁니다. 예시 입력과 기대 결과를 JSON 파일로 두고 양쪽 테스트가 같은 파일을 돌리게 해서 어긋남을 막습니다. 문법 파서는 앱에만 두고, 서버는 파싱된 구조(`Field` 목록)만 받아 검증합니다.

## 모듈과 계층

순수 Kotlin `core:domain`을 새로 두고, 화면 모듈은 도메인의 인터페이스만 보게 합니다. 저장 구현(`core:data`)은 `app`이 DI로 연결합니다.

```
화살표는 의존 방향

app (내비게이션, DI 연결)
 └─▶ feature 모듈 (화면과 ViewModel)
       연결(새, 첫 화면) · 피드 · 작성·상세 · 검색 · 프로필 · 알림(새) · 계정(새)
       ├─▶ core:domain (순수 Kotlin, 새)
       │     모델, 규칙, use case, 저장소 인터페이스, 인라인 문법
       └─▶ core:designsystem (공통 컴포넌트, 테마)

core:data (저장소 구현: Firestore, 검색, Room) ──▶ core:domain
 ├─▶ core:database (Room: 임시글, 캐시)
 └─▶ core:network (Firebase, 함수·검색 클라이언트)
       ┄┄호출┄┄▶ Cloud Functions (TS): 발행·삭제 연쇄, 인덱스 동기화, 신고 판단, 알림

core:testing (새, 가짜 저장소, 공통 테스트 사례) ──▶ core:domain
```

지금은 feature 모듈이 `core:data`의 `SocialGraph`를 직접 받고, `NewPostScreen`은 `LocalCatalog`까지 읽습니다. 바뀐 구조에서는 화면에서 `core:data`로 가는 선이 없습니다.

**의존성 연결.** 손으로 짠 `SocialGraph`를 Hilt로 바꿉니다. 앱을 켤 때의 `runBlocking`이 없어지고, ViewModel은 필요한 use case만 받습니다. 로그인하지 않은 상태에서는 쓰기 use case가 거부하고, `SampleSocial.ME`로 대신하는 경로는 없앱니다.

**가짜 데이터의 자리.** `InMemorySocialStore`, `SampleSocial`, `LocalCatalog`, assets JSON은 `core:testing`과 미리보기에서만 씁니다. 디버그 빌드에서 예시 데이터가 필요하면 Firebase 에뮬레이터에 넣습니다.

**화면 한 벌.** 매거진 Editorial 피드·프로필 잔재는 삭제했고(2026-11-10), SNS는 `FeedScreen`·`MyProfileScreen`·글 상세·작성 화면만 둡니다. 연결 화면(`feature:graph`)이 앱의 첫 화면입니다.

**작성 상태 기계.** `NewPostScreen`(1,317줄)의 `remember` 상태를 `core:domain`의 `ComposerState`와 순수 함수 `reduce(state, event)`로 옮깁니다. 이벤트는 글자 입력, 양식 부르기, 블록 닫기, 되돌리기, 모드 전환, 장 추가·이동·빼기, 발행입니다. ViewModel은 상태를 `SavedStateHandle`과 Room 임시글에 남기고, 화면은 그리기만 합니다. 명세의 작성 규칙을 이 함수에 대한 테스트로 옥길 수 있습니다.

**제자리가 아닌 것들.** `InlineGrammar`와 그 테스트는 함께 `core:domain`으로 옮깁니다. 최근 검색은 Room에서 `users/{uid}/private/meta`로 옮깁니다. 임시글 테이블은 `body`에 JSON을 넣는 예전 스키마 대신 `ComposerState` 직렬화 한 칸과 저장 시각으로 바꿉니다.

## 정할 것과 다음 단계

네 가지 모두 권장안으로 확정했습니다(2026년 10월 28일). 구조 결정 단계는 끝났습니다.

| 결정 | 확정 | 고르지 않은 선택 |
| --- | --- | --- |
| 블록·링크 모델과 컬렉션 구조 | 이 문서의 목표 모델과 Firestore 구조 그대로 | 없음. 명세가 이 구조를 요구한다 |
| 검색 엔진 | 별도 엔진. Meilisearch로 확정(2026년 10월 30일 시험 통과, [search.md](search.md)). **2026년 11월 9일 보류를 제안(결정 대기)**: SNS가 부가 기능이 되고 연결 화면의 찾기는 내 블록만 보므로, 공개 글이 많아질 때까지 앱 안 검색으로 가는 안 | 검색 없이 출시하고 `@키워드`만 Firestore로 지원 |
| Cloud Functions 범위 | 이 문서의 표 전부. 글·블록·링크 쓰기는 함수만 | 앱이 직접 쓰고 보안 규칙만으로 검증(연쇄·유일성이 약해짐) |
| 모듈·DI·화면 | `core:domain`, `core:testing` 추가, Hilt. 매거진 Editorial 잔재 삭제·피드/마이 이름 정리(2026-11-10) | 수동 DI 유지 |

**개발 단계.** 화면이 아직 완성되지 않아 기능 단위로 화면과 서버를 함께 끝내는 순서로 바꿨습니다(2026년 10월 28일). 아래 "지금 상태"는 2026년 11월 9일 기준입니다. 11월 9일에 앱 코드 전체를 빌드 확인 뒤 커밋했습니다(core:domain·core:model·core:data 테스트, Cloud Functions 테스트 59개 통과).

| 단계 | 화면 | 도메인·데이터 | 서버 | 지금 상태 |
| --- | --- | --- | --- | --- |
| 0. 기반 | — | 모델, 값 검증, 이름 규칙 | 프로젝트, 보안 규칙, 인덱스 | 완료. 쌓인 코드의 빌드 확인이 남음 |
| 1. 화면 목록과 기준 | 화면 목록과 흐름, 디자인 기준 | 가짜 저장소 | — | 완료 |
| 2. 작성 | 인라인·기록 모드, 장 줄, 사진·기존 블록 추가, 발행 안내, 임시글, 발행 | `Grammar`, `ComposerState`, 발행 규칙 | `publishPost` | 구현됨. 기록 자료형(블록 링크), 상위 자료형(인라인 `#키:상위`·기록 모드·발행 wire `parent`, 2026-11-10), 복사해 고치기(`forkOf`), 장소·날짜, 오류 칸 표시, 최근 모드 기억. 남음: 링크 칸 여러 블록(10개) UI 다듬기 |
| 3. 글 상세 | 장 넘기기, 블록 카드, 좋아요·댓글·담기, 블록 시트, 양식 저장 | 글·블록 읽기, 반응 | 반응 집계, `deletePost` | 대부분. 블록 시트(링크 블록 보기, 장으로 넣기, 양식 저장) 있음 |
| 4. 마이 프로필 | 수와 목록, 기록 목록·편집, 내 기록(양식), 설정 | 블록 편집 규칙, 양식 | `republishBlock`, `setBlockVisibility`, `deleteBlock` | 대부분. 프로필 안 검색(칸 조건), 아카이브 모자이크, 내 블록 편집. 아카이브 노트는 명세만. 연결 화면이 첫 화면이 되면서 역할을 다시 볼 것 |
| 5. 피드·다른 프로필 | 피드 카드, 오늘의 기록, 다른 프로필, 팔로우 | 랭킹 점수 | 요약 갱신, 팔로우 집계 | 피드는 실데이터. 다른 프로필 디자인은 열린 결정 |
| 6. 검색 | 탐색, `#` 조건, 결과 | 질의 해석, 칸 조건 | 검색 엔진, 동기화, 범위 키 | 앱 안 검색으로 동작(공개 글 최근 200개를 읽어 칸 조건·블록 자료형까지 거름, 결과는 모자이크, 첫 화면은 지금 뜨는 글). Meilisearch는 시험만 통과, 아직 붙이지 않음(보류 제안, 결정 대기) |
| 7. 계정 | 가입·로그인, 프로필 편집, 계정 삭제 | — | `createProfile`, `updateProfile`, 계정 삭제·복구 | 서버 함수 있음. 앱은 첫 로그인 프로필 화면 있음 |
| 8. 알림·신고·차단 | 알림, 신고·차단 화면 | — | 알림, AI 신고 판단, 운영자 페이지 | 서버 함수 있음(신고 판단은 규칙 기반 임시판). 알림은 SNS 상단 바 종(하단 탭 아님, 구현됨). 운영자 페이지 없음 |
| **10. 연결 화면** (새) | 은하·구름·보어 껍질, 원자 보기, 블록 시트 확장, 편집 칸, 찾기(단어만), 빈 상태 | 그래프 모델(이어진 덩어리, 같은 기록, 껍질 배치) | 상위 자료형 검사(한 칸만, 순환 금지, 내 블록만) — 서버 구현됨(2026-11-09), 링크 칸 여러 블록 색인 | 구현됨(2026-11-09): `core:domain` graph(테스트 15개), `core:data` GraphData, `feature:graph`. 서버 createBlock·republishBlock 정리·링크 칸 여러 블록·parentId 완료. 남음: 기기에서 써 보며 다듬기, 점수·통화·테이블·장소 칸의 원자 보기 편집 |
| 11. 내비게이션 전환 (새) | 첫 화면을 연결 화면으로, 연결 화면 하단 바 숨김, 피드 버튼, 알림 종 이동 | — | — | 구현됨(2026-11-09): 첫 화면 `graph`, 연결 화면은 하단 바 없음, 상단 바 + 기록 만들기 · 피드 버튼. 알림 종은 피드 쪽 상단 바 |
| 9. 출시 준비 | 접근성 | — | Blaze 전환·예산 알림, 성능 | 시작 전 |

**다음 순서.** 기기에서 연결 화면을 써 보며 다듬기 → 원자 보기에서 나머지 자료형 편집 → 남의 블록(나중).

각 기능 단계는 화면을 가짜 저장소로 먼저 만들고, 도메인 → 서버 → 실제 연결 순서로 끝냅니다. 화면이 아직 완성되지 않아, 서버를 먼저 다 쌓지 않고 기능 단위로 끝까지 갑니다.

- [x] 네 가지 결정 확정
- [ ] Firebase 프로젝트 만들기와 `google-services.json` 받기
- [x] 명세의 "조회" 절을 검색 문서 모양에 맞춰 고치기
