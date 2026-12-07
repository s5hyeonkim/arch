# DB 설계

글과 블록은 서로를 담지 않고 `links` 문서로만 이어집니다. 한 글에 블록이 여러 개, 한 블록에 글이 여러 개인 다대다 관계입니다.

## 관계도

```
users ──1:N──▶ posts ──1:N──▶ links ◀──1:N── blocks
users ──소유 1:N──────────────────────────▶ blocks

users   uid, handle, 수, state
        하위: private/meta, templates, bookmarks, notifications
posts   frames[] + 블록 요약, listable, 반응 수
        하위: likes, comments
links   문서 id = postId_blockId, publishedHere
blocks  keyword, title, fields[], version
        하위: versions (최근 5판)
        이름 예약: blockNames/{uid}_{keyword}_{titleKey}
```

follows, blockings, handles, reports는 아래 표에 있습니다.

글의 장 순서는 `posts.frames`에 있고, `links`는 "이 블록을 링크한 글"을 찾기 위한 역방향 기록입니다. 두 곳은 발행 트랜잭션이 항상 함께 고칩니다.

## 문서 스키마

핵심은 `posts`, `blocks`, `links` 세 컬렉션이고, 나머지는 사용자와 반응 기록입니다. 타입은 Firestore 타입이고, 길이 제한은 명세의 "길이와 개수"를 따릅니다.

### posts/{postId}

| 필드 | 타입 | 필수 | 설명 |
| --- | --- | --- | --- |
| authorId | string | 예 | 작성자 uid |
| author | map | 예 | name, handle, photoPath 복사본. 프로필 수정 때 함수가 갱신 |
| title | string | 아니오 | 60자 이하 |
| body | string | 아니오 | 5,000자 이하. 인라인 문법은 발행 때 빠지고 일반 문장만 남는다 |
| frames | array\<map> | 예 | 장 줄 순서. 사진 최대 10 + 블록 최대 20 |
| frames[].kind | string | 예 | `photo` 또는 `block` |
| frames[].path | string | 사진 | Storage 경로 |
| frames[].caption | string | 아니오 | 사진 장의 캡션(40자, 한 줄). 블록 장은 캡션을 저장하지 않는다(타이틀·키워드로 만듦) |
| frames[].blockId | string | 블록 | 블록 id |
| frames[].summary | map | 블록 | keyword, title, ownerId, archiveNo, preview(앞 세 칸의 key·표시 문자열), visibility, moderation, version |
| keywords | array\<string> | 예 | 링크한 블록들의 키워드. 피드 키워드 점수용 |
| visibility | string | 예 | `public` 또는 `private` |
| moderation | string | 예 | `normal`, `review`, `removed` |
| listable | bool | 예 | 공개이고, moderation이 normal이고, 작성자가 삭제 유예 중이 아니면 true. 함수가 갱신하고, 목록 쿼리와 보안 규칙은 이 값 하나만 본다 |
| likeCount, commentCount, bookmarkCount | int | 예 | 함수가 갱신 |
| lastComment | map | 아니오 | 피드 카드의 "최근 댓글 한 줄"(2026-11-05). {id, authorId, authorHandle, body, createdAt}. body는 앞 80자. 보이는 댓글이 없으면 필드 없음. 함수만 쓴다 |
| reactionScore | double | 예 | ln(1 + 담기×3 + 댓글×2 + 좋아요) |
| publishedAt, updatedAt | timestamp | 예 | 처음 발행, 마지막 다시 발행 |

### blocks/{blockId}

| 필드 | 타입 | 필수 | 설명 |
| --- | --- | --- | --- |
| ownerId | string | 예 | 발행한 큐레이터 |
| keyword | string | 예 | 정규화된 키워드, 20자 이하 |
| title | string | 예 | 타이틀, 40자 이하 |
| titleKey | string | 예 | 유일성 검사용 정규화 타이틀 |
| fields | array\<map> | 예 | 최대 30개. 항목마다 key, type, value |
| fields[].type | map | 예 | kind(`text`, `url`, `items`, `percent`, `number`, `score`, `money`, `date`, `table`, `place`, `block`, `parent`) + max, code, rows, cols 중 해당하는 것 |
| fields[].value | 자료형별 | 아니오 | text·url은 string, date(화면 이름 "기간", 2026-11-11)는 `YYYY/MM/DD` 또는 `YYYY/MM/DD~YYYY/MM/DD` string, items는 array\<string>, percent·number·score는 double, money는 int(최소 단위), table은 array<{k, v}>, place는 {name, kakaoId?, address?, area?, x?, y?, category?}(kakaoId가 없으면 확인 안 된 장소. 숫자면 카카오 장소, `g:` + id면 구글 장소(2026-11-22, 지도 열기도 구글). area는 시·구·동), block은 {label, blockId?, keyword?, title?, ownerId?}(다른 블록을 가리킴. blockId가 없으면 확인 안 된 블록. keyword·title·ownerId는 발행할 때 서버가 원본 블록에서 다시 적는다, 2026-11-06). **block은 한 칸에 10개까지**: 하나면 위 객체, 여럿이면 그 객체의 목록(2026-11-09, 예전 하나짜리 값도 그대로 읽힘). **parent**(상위 자료형)는 block과 같은 객체 하나. 내 블록만 확인되고, 남의 블록이면 글자만 남는다. 비운 값은 null |
| photos | array\<string> | 아니오 | 기록 사진 Storage 경로(3장까지, 첫 장이 대표, 2026-11-10). `users/{uid}/blocks/{blockId}/{이름}.jpg`, 원 표시용 작은 사진은 같은 이름 뒤에 `_t`. 함수만 쓴다(createBlock·republishBlock이 확인), 기록을 지우면 파일도 지운다 |
| body | string | 아니오 | 본문(2026-11-30). 기록마다 긴 글 하나, 글자와 줄바꿈만(서식 없음). 5,000자까지, 빈 줄 셋 이상은 둘로. 함수만 쓴다(`setBody`), 빈 값이면 지운다 |
| recordedEnd | timestamp | 아니오 | 기간 끝(2026-11-30, 화면 말 `기간`). 없으면 한때. `setRecordedAt`의 `end`로만 쓴다. 시작(`recordedAt`)보다 앞서지 않고 1년 안 |
| recordedAt | timestamp | 아니오 | 사용자가 바꾼 기록 시간(2026-11-11, `setRecordedAt`). 있으면 앱이 createdAt 대신 시간 줄·통계에 쓴다 |
| visibility | string | 예 | 처음엔 발행한 글을 따름. `public`·`private`, 공유 묶음 기록은 `members`(2026-11-13, 멤버만 읽음. listable은 늘 false) |
| shareId | string | 아니오 | 공유 묶음 id(= 맨 위 기록 id, 2026-11-13). 공유를 시작하면 묶음의 주인 기록에, 묶음 안에 새로 만든 기록에 적는다. 규칙은 이 값으로 `shares` 멤버에게 읽기를 연다 |
| moderation | string | 예 | `normal`, `review`, `removed` |
| parentId | string | 아니오 | 상위 자료형 칸이 가리키는 내 블록 id(확인된 것만, 없으면 null). 발행·다시 발행·만들기 때 서버가 칸에서 뽑아 적는다. 상위 블록을 지울 때 자식을 찾는 데 쓴다(2026-11-09) |
| originPostId | string | 아니오 | 처음 발행한 글. 글 없이 만든 블록(createBlock)이면 null. 그 글이 지워지면 null |
| version | int | 예 | 다시 발행할 때마다 +1 |
| archiveNo | int | 예 | 아카이브 번호. 주인이 이 키워드로 발행한 몇 번째 블록인가(1부터). 처음 발행할 때 한 번 매기고 다시 발행해도, 앞 블록이 지워져도 바뀌지 않는다. 장 크게 보기의 "키워드 ARCHIVE · No. 012" |
| forkOf | map | 아니오 | 남의 블록을 복사해 고친 블록이면 `{blockId, ownerId}`(원작 블록과 원작자). 처음 발행 때만 적고 바뀌지 않는다. 장 머리에 `글 핸들 · 원작 원작자`(2026-11-05, 표기는 2026-11-09) |
| ownerViewLinkCount | int | 예 | 블록 목록의 "장에 넣은 글 수"(남의 공개 글 + 내 모든 글) |
| foreignLinkCount | int | 예 | 남의 글 수. 삭제·비공개 확인 문구용 |
| listable | bool | 예 | posts의 listable과 같은 규칙 |
| createdAt, updatedAt | timestamp | 예 |  |

`blocks/{blockId}/versions/{version}`에는 title, fields, savedAt을 최근 5판까지 남깁니다.

### links/{postId}_{blockId}

| 필드 | 타입 | 필수 | 설명 |
| --- | --- | --- | --- |
| postId, blockId | string | 예 |  |
| postAuthorId, blockOwnerId | string | 예 | "남의 글" 판정과 알림용 |
| publishedHere | bool | 예 | 이 글에서 발행한 블록인가. 본문 아래 링크와 글 삭제 연쇄에 씀 |
| postListable | bool | 예 | 글의 listable 복사본. 남에게 보이는 글만 고를 때 씀 |
| createdAt | timestamp | 예 |  |

### users/{uid}

| 필드 | 타입 | 필수 | 설명 |
| --- | --- | --- | --- |
| name | string | 예 | 표시 이름 |
| handle | string | 예 | 아이디. `handles`와 함께 바뀜 |
| photoPath | string | 아니오 | Storage 경로 |
| bio | string | 아니오 | 150자 이하 |
| followerCount, followingCount, publicPostCount | int | 예 | 함수가 갱신 |
| state | string | 예 | `active` 또는 `deleting` |
| createdAt | timestamp | 예 |  |

### shares/{rootId} (2026-11-13)

공유 묶음. 함수만 쓴다. 주인과 멤버가 읽는다(`memberIds`).

| 필드 | 타입 | 설명 |
| --- | --- | --- |
| rootId | string | 맨 위 기록 id(문서 id와 같음) |
| ownerUid | string | 주인 |
| name | string | 초대할 때의 묶음 이름(정한 이름 또는 맨 위 타이틀) |
| members | map\<uid, string> | `owner`·`editor`·`viewer` |
| memberIds | array\<string> | members의 uid(주인 포함). 내가 든 공유 찾기(`array-contains`)와 규칙 |
| pending | map\<uid, string> | 대기 중 초대의 역할 |
| ended | bool | 공유를 끝냄. 멤버는 못 읽고 주인만 남은 기록을 본다 |
| createdAt, updatedAt | timestamp | |

`users/{uid}/shareInvites/{rootId}`: 받은 초대 `{ rootId, ownerUid, ownerHandle, name, role, createdAt }`. 받은 사람만 읽고, 답은 `respondShare`. 14일 지나면 답할 때 없는 것으로 친다.

`shares/{rootId}/cinemaHeartLikes/{photoId}_{uid}` (2026-11-24): 시네마 사진 하트. **멤버만** 읽기·본인 문서 쓰기(앱 직접). 사진당 인당 문서 하나.

| 필드 | 타입 | 설명 |
| --- | --- | --- |
| uid | string | 누른 사람(= 문서 id 뒤) |
| photo | string | Storage 경로(프레임 사진) |
| photoId | string | SHA-256 hex 40자(문서 id 앞) |
| createdAt | timestamp | |

### users/{uid}/notifications, pushTokens, settings/notifications (2026-12-03)

알림 줄: `kind`(ShareInvite·ShareRecord·ShareJoined·Report, 예전 소셜 종류도 같은 곳), `title`, `body`, `shareId`, `targetBlockId`, `count`(새 기록 묶음), `lastPushAt`, `read`, `createdAt`, `updatedAt`. 앱은 `read`만 바꿀 수 있음.
`pushTokens/{fid}`: 이 기기의 FCM 설치 ID(V1 등록, 토큰과 같은 값). `platform`(android), `updatedAt`. 본인만 쓰고 지움.
`settings/notifications`: `push`, `shareInvite`(없으면 켬), `mutedShares`(멤버 알림을 끈 공유 기록 id, 500개까지). 예전 키 `shareRecord`, `shareJoined`, `recordHidden`은 규칙상 남아도 되지만 서버가 보지 않음(12-03).

### publicLinks/{token} (2026-12-01)

링크 공개 토큰 → 기록. `blockId`, `ownerId`, `children`(하위 포함), `createdAt`. 함수만 읽고 쓴다(규칙은 모두 막음). 블록에는 같은 값을 `publicLink {token, children, at}`로 두고, 앱은 이것으로 켜짐과 주소를 안다. 둘이 어긋나면(토큰 다름) 페이지는 404.

### crashReports/{id} (2026-12-01)

앱이 꺼진 이유 보고. 다음에 켤 때 뜨는 창의 [보고하기]. `uid`, `error`(오류 이름과 메시지, 300자), `stack`(8000자), `appVersion`, `device`, `sdk`, `createdAt`. 로그인한 사람이 자기 것만 만든다(규칙), 읽기는 콘솔만. 서버가 없거나 실패하면 앱이 안드로이드 공유 창으로 넘긴다.

### 나머지 컬렉션

| 경로 | 필드 |
| --- | --- |
| `users/{uid}/private/meta` | allPostCount(int), recentSearches(array<{kind: "query" 또는 "user", query 또는 uid·handle·photoPath, at}>, 20개), notify(map\<kind, bool>), handleChangedAt, deleteRequestedAt(timestamp 또는 null) |
| `users/{uid}/settings/keywordColors` | colors(map\<종류, int 0~9>), updatedAt. 연결 화면·새 기록의 종류 점 색. 앱이 직접 쓴다(본인만, 키는 colors·updatedAt, 종류 500개까지). 고른 적 없는 종류는 이름 해시 % 10(2026-11-10) |
| `users/{uid}/settings/ui` | skin(`default`·`diary`), updatedAt. 보기 공통 스킨(2026-11-23). 앱이 직접 쓴다(본인만) |
| `users/{uid}/settings/shop` | owned(array\<string>), handFont, titleFont, stampPack, stickerPack, updatedAt. 꾸미기 샵 보유·적용(2026-11-23). 번들+승인 UGC `itemId`. 무료만 claim/apply. **유료·Play Billing·정산은 추후**(지금은 `priceWon` 표시·잠김만, 결제 필드 없음). 정책은 [graph-screen.md](spec/graph-screen.md) 「스토어 정책」. 앱이 직접 쓴다(본인만) |
| `shopSubmissions/{id}` | uid, kind(`stamp`\|`sticker`), title(20자), previewPath, priceWon, attestOk(true), status(`pending`\|`approved`\|`rejected`\|`removed`), rejectReason?, reviewerId?, listingId?, createdAt, updatedAt. 본인 create(pending)·본인 읽기(+ pending은 로그인 읽기). 승인/거절·내리기는 함수만(2026-11-23) |
| `shopListings/{id}` | itemId(`ugc-{submissionId}`), slot(`stamp`\|`sticker`), skinScope(`diary`), title, priceWon, previewPath(`shop/public/{id}.jpg`), creatorUid, submissionId, approvedAt, updatedAt. 로그인 읽기. 쓰기는 `reviewShopSubmission`만(2026-11-23) |
| Storage `shop/{uid}/{id}.jpg` | 신청 미리보기. 본인 올리기·읽기(jpeg, 2MB). 승인 후 함수가 `shop/public/{listingId}.jpg`로 복사(로그인 읽기, 쓰기는 Admin만) |
| `users/{uid}/settings/groupNames` | names(map\<핵 기록 id, string 20자>), updatedAt. 연결 화면 묶음(은하) 이름. 정하지 않으면 최상위 부모(핵)의 타이틀. 앱이 직접 쓴다(본인만, 키는 names·updatedAt, 500개까지). 비우면 그 키를 지운다(2026-11-11) |
| `users/{uid}/templates/{keyword}` | keyword, fields(array<{key, type, tableKeys?}>), updatedAt. tableKeys는 테이블 칸의 표 안 키(가장 최근 블록 것). 문서 id = 정규화된 키워드. 글 발행(publishPost)과 블록 다시 발행(republishBlock) 때 그 블록의 칸 구성으로 **덮어쓰고**(뺀 칸은 지움, 상위·블록 자료형은 키와 자료형만, 2026-11-09), 앱은 켤 때 읽어 기기 양식(Room `curator_forms`)과 합치며 양식으로 저장·편집·이름 바꾸기·삭제를 직접 적는다(2026-11-05) |
| `users/{uid}/archive/{keyword}` | keyword, lastArchiveNo(int, 이 키워드로 마지막에 매긴 아카이브 번호), updatedAt. publishPost만 쓴다(앱은 읽기만, 지울 수 없음). 양식과 따로 둔 것은 양식을 지우면 번호가 1부터 다시 매겨지기 때문(2026-11-03) |
| `users/{uid}/bookmarks/{postId}` | postId, postAuthorId, savedAt |
| `users/{uid}/notifications/{id}` | kind, actorIds(묶음, 최근 3명), actorCount, targetPostId, targetBlockId, read, createdAt, updatedAt |
| `handles/{handle}` | uid, reservedAt |
| `rateLimits/{uid}` | 동작 이름마다 map\<창 초, {start(ms), count}>, updatedAt. 함수만 읽고 쓴다(앱은 읽기·쓰기 모두 막힘). 계정 삭제 때 지운다(2026-11-12, api.md "횟수 제한") |
| `explore/hot` | items(array<{postId, authorId, authorName, title, cover: {photoPath} 또는 {keyword, title}, reactionScore}>, 20개), updatedAt. 검색 첫 화면의 지금 뜨는 글. 로그인한 사람은 읽기, 쓰기는 함수만 |
| `blockNames/{uid}_{keyword}_{titleKey}` | blockId. `/`는 문서 id에 못 쓰므로 퍼센트 인코딩 |
| `posts/{postId}/likes/{uid}` | uid, createdAt |
| `posts/{postId}/comments/{id}` | authorId, author(복사본), body(500자), moderation, createdAt, updatedAt |
| `follows/{followerId}_{followeeId}` | followerId, followeeId, createdAt |
| `blockings/{blockerId}_{blockedId}` | blockerId, blockedId, createdAt |
| `reports/{id}` | 앱이 쓰는 칸: reporterId, target{kind, id, ownerId}, reason, note(500자, 선택), createdAt(서버 시각). kind는 `post`·`block`·`comment`·`user`·`shopListing`, reason은 `spam`·`hate`·`sexual`·`violence`·`impersonation`·`copyright`·`other`. 댓글의 id는 `{postId}/{commentId}`. 샵 리스팅 신고는 `reportShopListing` Callable이 listing 삭제·submission `removed`까지(2026-11-23). 함수가 쓰는 칸: ai{type, severity, evidence, model, at}, status(`hidden`·`queued`·`dismissed`), handlerId, appeal{text, at, result} |

## 쿼리와 복합 인덱스

목록 쿼리는 모두 필드 하나(`listable`)와 정렬 필드 하나로 끝나도록 설계했습니다. 공개·신고 상태·계정 삭제 여부를 따로 거르면 인덱스가 세 배로 늘고, 보안 규칙과 쿼리를 맞추기도 어렵기 때문입니다. 복합 인덱스는 여덟 개가 필요합니다.

| 화면·작업 | 쿼리 | 복합 인덱스 |
| --- | --- | --- |
| 피드 후보 | posts: listable == true, publishedAt ≥ 14일 전, publishedAt 내림차순, 300개 | listable, publishedAt desc |
| 다른 프로필 글 목록 | posts: authorId ==, listable == true, publishedAt 내림차순 | authorId, listable, publishedAt desc |
| 오늘의 기록 | posts: authorId in (내가 팔로우한 사람, 30명씩 나눠), listable == true, publishedAt ≥ 24시간 전, publishedAt 내림차순. 사람마다 가장 최근 글 하나만 남김 | 위 인덱스와 같음 |
| 마이 프로필 글 목록 | posts: authorId == 나, publishedAt 내림차순 | authorId, publishedAt desc |
| 마이 프로필 블록 목록 | blocks: ownerId == 나, createdAt 내림차순 | ownerId, createdAt desc |
| 기존 블록 고르기(내 것) | blocks: ownerId == 나, updatedAt 내림차순 | ownerId, updatedAt desc |
| `@` 검색으로 링크할 남의 블록 | blocks: keyword ==, titleKey ==, listable == true | keyword, titleKey, listable |
| 이 블록을 링크한 글(남이 볼 때) | links: blockId ==, postListable == true | blockId, postListable |
| 팔로워·팔로잉 목록(내 것만) | follows: followeeId == 나 / followerId == 나, createdAt 내림차순 | followeeId, createdAt desc · followerId, createdAt desc (두 개) |

복합 인덱스가 필요 없는 읽기는 다음과 같습니다.

- 문서 하나 읽기: 글 상세, 내 좋아요 여부(`likes/{나}`), 팔로우 여부(`follows/{나_상대}`), 내 블록 이름 찾기(`blockNames/{나_키워드_타이틀}`).
- 장 줄의 블록 본문: `frames[].blockId`로 문서를 묶어 읽는다. 피드 카드는 `summary`만 쓰므로 읽지 않는다.
- 하위 컬렉션 하나를 정렬해 읽기: 댓글, 담은 글, 알림, 내 양식.
- 함수의 연쇄 처리: links를 postId 또는 blockId 하나로 거르는 쿼리.

남의 공개 블록 둘러보기, `@키워드` 검색, 단어 검색은 Firestore가 아니라 검색 엔진이 맡습니다. 운영자 대기열은 reports에 status, createdAt 인덱스를 하나 더 둡니다.

## 쓰기 흐름과 일관성

발행은 트랜잭션 하나로 끝내고, 그 밖의 갱신(검색, 요약, 알림, 일부 수)은 트리거가 몇 초 뒤에 따라잡습니다. 글 하나의 발행은 현재 한도(장 30, 블록 20) 안에서 쓰기 150건을 넘지 않아, 트랜잭션 한도 500건 안에 들어갑니다.

### 발행과 다시 발행(`publishPost`)

1. **검증.** 길이·개수, 자료형별 값, 기존 블록을 읽을 수 있는지(공개이거나 내 것), 블록 주인과 차단 관계가 아닌지 확인한다.
2. **트랜잭션 읽기.** 기존 블록 문서들, 새 블록의 `blockNames` 예약, 수정이면 예전 글과 그 링크들.
3. **트랜잭션 쓰기.**
   - 새 블록과 예약 문서. 새 블록마다 `archive/{키워드}`의 lastArchiveNo를 트랜잭션으로 올려 archiveNo로 적는다. 같은 이름이 있으면 실패를 돌려주고, 앱은 "이미 있는 블록을 링크할까요?"를 묻는다.
   - 공개 글에 들어간 내 비공개 블록을 공개로 바꾼다.
   - 글 문서. frames의 블록 요약, keywords, listable을 함께 적는다.
   - 링크 문서를 지금 장 줄에 맞게 더하고 뺀다.
   - 그 키워드의 양식을 이 블록의 키와 자료형으로 바꾼다(가장 최근 블록이 양식).
   - 글 수(모든 글, 공개 글)를 올린다.
4. **트리거.** 검색 인덱스 동기화, 블록의 ownerViewLinkCount·foreignLinkCount 다시 세기, 남의 블록을 링크했으면 그 주인에게 알림.

### 블록 다시 발행과 요약 갱신

블록 문서는 트랜잭션으로 바꾸고 이전 판을 `versions`에 남깁니다. 그 다음 트리거가 links를 blockId로 찾아, 링크한 글마다 frames 배열의 요약 하나를 읽고 고쳐 씁니다. 배열 원소 하나만 바꿀 수 없으므로 글 단위로 읽고-씁니다. 그동안 피드 카드는 몇 초 동안 예전 요약을 보일 수 있고, 글 상세는 블록 문서를 직접 읽으므로 바로 맞습니다. 요약의 version이 블록보다 작으면 앱이 블록 문서를 다시 읽습니다.

### 카운터

좋아요·댓글·담기·팔로우는 앱이 문서를 만들고 지우며, 트리거가 수와 reactionScore를 트랜잭션으로 고칩니다. 같은 이벤트가 두 번 전달될 수 있으므로, 트리거는 이벤트 id를 기록해 한 번만 반영합니다. 한 문서는 초당 쓰기 횟수가 제한되므로, 인기 글에 반응이 몰리면 분산 카운터로 바꿉니다. 출시 초기에는 필요 없습니다.

### 연쇄 삭제

| 동작 | 지우는 것 | 고치는 것 |
| --- | --- | --- |
| 글 삭제 | 글, likes·comments 하위 문서, 그 글의 links, 그 글에만 링크된 내 블록(과 versions·blockNames·검색 문서), 다른 사람의 담기 | 남은 블록의 originPostId를 null로, 글 수 |
| 블록 삭제 | 블록, versions, blockNames, links, 검색 문서 | 링크한 글들의 frames에서 그 장을 뺀다 |
| 장에서 빼기 | 그 링크 하나 | 그 글의 frames, 블록의 링크 수 |
| 계정 영구 삭제 | 내 글 전부(글 삭제 연쇄), 내 블록 전부(블록 삭제 연쇄), 내가 단 댓글·좋아요, follows 양방향, blockings, 하위 컬렉션 전부, handles, Storage 파일 | 상대방 수, 신고 기록의 신고자 익명화 |

다른 사람의 담기, 내가 단 댓글과 좋아요를 찾으려면 컬렉션 그룹 쿼리가 필요합니다. 그래서 bookmarks에 postId, likes에 uid 필드를 두고, `bookmarks.postId`, `comments.authorId`, `likes.uid`에 컬렉션 그룹 단일 필드 인덱스를 켭니다. 연쇄는 문서가 많을 수 있어 500건씩 나눠 지우고, 중간에 멈춰도 다시 실행하면 이어서 끝나게 만듭니다.

## 검색 인덱스 스키마

검색 엔진에는 블록과 글을 두 컬렉션으로 넣고, 비공개 문서도 함께 넣습니다. 내 프로필 검색이 내 비공개 글까지 찾아야 하기 때문입니다. 대신 앱은 검색 엔진에 직접 접근하지 않고, 함수가 발급한 사용자별 범위 키로만 검색합니다. 그 키에는 `listable = true 또는 ownerId = 나`라는 필터가 박혀 있어 남의 비공개 문서는 보이지 않습니다.

### blocks_idx (문서 하나 = 블록 하나)

| 필드 | 타입 | 쓰임 |
| --- | --- | --- |
| id, ownerId | string | 정확 일치 필터 |
| keyword | string | `@키워드` 정확 일치 |
| title | string | 단어 검색 |
| keys | string[] | `#키` 존재 여부, 단어 검색 |
| v.{키}.text | string | 글자 포함 필터, 단어 검색 |
| v.{키}.items | string[] | 항목 정확 일치 필터 |
| v.{키}.url | string | 주소 |
| v.{키}.date | string | 날짜 `YYYY/MM/DD`. 글자 순서가 날짜 순서라 이상·이하와 앞부분(`2025/04`) 비교가 된다(2026-11-10) |
| v.{키}.pct, v.{키}.num, v.{키}.score{N} | float | 이상·이하 |
| v.{키}.money_{코드} | int | 같은 통화 안에서 이상·이하 |
| v.{키}.pairs | string[] | `a=1` 쌍 정확 일치 |
| v.{키}.place | string | 장소 이름과 주소(단어 검색) |
| v.{키}.block | string | 블록 자료형 칸이 가리킨 블록의 글자(`@키워드 타이틀`, 단어 검색) |
| v.{키}.area | string[] | 주소의 시·구·동(`서울`, `성동구`, `성수동`). 동네 필터 정확 일치 |
| v.{키}.geo | {lat, lng} | 2차: 거리 필터 |
| postIds | string[] | 이 블록을 발행·링크한 글. 공개 글만 |
| myPostIds | string[] | 주인의 비공개 글까지 포함. 내 프로필 검색용 |
| listable | bool | 공개 검색 범위 |
| updatedAt | int | 동기화 순서 확인 |

필드 이름에 자료형 꼬리표를 붙이므로, 내 양식에서 `#도수`가 백분율이면 앱은 `v.도수.pct`만 거릅니다. 같은 키를 숫자로 쓴 남의 블록(`v.도수.num`)은 저절로 빠집니다. 필드 이름이 사용자가 지은 키로 늘어나므로, 검색 엔진이 동적 필드를 받는지가 제품 선택 기준에 들어갑니다.

### posts_idx (문서 하나 = 글 하나)

| 필드 | 타입 | 쓰임 |
| --- | --- | --- |
| id, authorId | string | 정확 일치 필터, 차단한 사람 빼기 |
| title, body | string | 단어 검색 |
| blockKeywords, blockTitles | string[] | 단어 검색 |
| blockText | string | 링크한 블록들의 값을 이어 붙인 글. 단어 검색 |
| keys | string[] | 링크한 블록들의 키. 단어 검색 |
| listable | bool | 공개 검색 범위 |
| reactionScore | float | 정렬 1순위 |
| publishedAt | int | 정렬 2순위, 앱의 신선도 계산 |

글의 검색 문서는 글을 발행할 때와 링크한 블록을 다시 발행할 때 다시 만듭니다. 블록이 비공개로 바뀌면 그 블록의 키워드·타이틀·값을 링크한 글들의 검색 문서에서 뺀다.

### users_idx (문서 하나 = 큐레이터 하나)

| 필드 | 타입 | 쓰임 |
| --- | --- | --- |
| id | string | 정확 일치 필터, 차단한 사람 빼기 |
| handle | string | 부분 일치 검색, 정확 일치 맨 위 |
| name | string | 단어 검색 |
| photoPath | string | 결과 줄의 사진 |
| followerCount | int | 정렬 |
| active | bool | 삭제 대기 계정 빼기 |

`users/{uid}`가 바뀔 때마다 다시 만듭니다. 내가 팔로우한 사람을 앞으로 올리는 일은 사람마다 다르므로 앱이 합니다.

## 로컬 DB (Room)

글과 블록을 다시 보여 주는 캐시는 Firestore의 오프라인 캐시가 맡으므로, Room에는 서버에 없는 것 두 가지만 둡니다.

| 테이블 | 칼럼 | 쓰임 |
| --- | --- | --- |
| `composer_draft` | id INTEGER PK(항상 0), schemaVersion INTEGER, state TEXT, updatedAt INTEGER | 임시글 하나. state는 `ComposerState`를 직렬화한 JSON |
| `upload_queue` | id TEXT PK, localUri TEXT, storagePath TEXT, status TEXT, attempts INTEGER, createdAt INTEGER | 발행 전에 사진을 올리는 대기열. 모두 올라가야 `publishPost`를 부른다 |

지금의 `drafts`(body에 JSON, tags 칸)와 `search_history`는 없앱니다. 최근 검색은 서버의 `users/{uid}/private/meta`로 옮기고, 출시 전이므로 마이그레이션 없이 스키마를 새로 만듭니다. 글 수정 중인 내용은 명세대로 임시글에 저장하지 않고, 화면 회전·프로세스 종료에만 대비해 `SavedStateHandle`에 둡니다.

## 수명과 한계

| 항목 | 기준 | 지키는 방법 |
| --- | --- | --- |
| 알림 | 90일 | 매일 정리 함수 |
| 최근 검색 | 20개, 30일 | 쓸 때 잘라 내고, 매일 정리 |
| 지금 뜨는 글 | 문서 하나, 20개 | 1시간마다 함수가 덮어씀 |
| 블록 이전 판 | 최근 5판 | 다시 발행할 때 가장 오래된 판 삭제 |
| 삭제 요청한 계정 | 30일 뒤 영구 삭제 | 매일 정리 함수 |
| 문서 크기 | 1MiB | 글 문서는 본문 5,000자와 장 30개 요약을 합쳐도 수십 KB |
| 한 문서의 쓰기 | 초당 약 1회가 안정 구간 | 인기 글의 카운터는 필요할 때 분산 카운터로 |
| 트랜잭션 쓰기 | 500건 | 발행은 150건 이하, 연쇄는 500건씩 나눔 |

두 가지는 지켜보며 바꿀 수 있게 둡니다.

- **피드 읽기 비용.** 피드를 열 때마다 후보 300개를 읽습니다. 사용자가 늘면 함수가 몇 분마다 후보 요약을 문서 몇 개에 묶어 두고, 앱은 그 문서만 읽게 바꿉니다.
- **많이 링크된 블록.** 검색 문서의 postIds와 다시 발행 때의 요약 갱신은 링크 수에 비례합니다. 한 블록이 수천 개 글에 링크되면 갱신을 나눠 처리하고, postIds는 검색 엔진의 별도 연결 문서로 옮깁니다.

신고 기록을 몇 년 보관해야 하는지는 법적 확인이 필요하며, 아직 정해지지 않았습니다.

## 기기 안 저장 (2026-12-04)

| 곳 | 담는 것 | 계정 구분 | 로그아웃 | 계정 삭제 |
| --- | --- | --- | --- | --- |
| Room `curator_forms` | 내 양식 사본(서버 `users/{uid}/templates`와 합침) | ownerId | 둠 | 지움 |
| Room `upload_queue` | 올리기 전 사진 대기열 | 없음 | 비움 | 비움 |
| Room `composer_draft` | SNS 글쓰기 임시글(1.0은 거의 안 씀) | 없음(한 줄) | 비움 | 비움 |
| Room `local_graph`, `local_social` | 기기 저장 모드(arch.backend=local) 전용 | ownerId / 한 줄 | 둠 | `local_graph` 그 계정 지움 |
| 설정 `graph_view` | 화면 상태, `recent_search` | 없음 | 최근 검색어 지움 | 최근 검색어 지움 |
| 설정 `auth` | 이 폰에서 로그인한 계정의 프로필 사본 | 계정마다 | 둠(다음 로그인 때 이름·아이디 바로 씀) | 그 계정 지움 |
| Firestore 기기 캐시 | 서버에서 받은 사본(오프라인) | 없음 | 비움(terminate 후 clearPersistence) | 비움 |
| 앱 폴더 `composer-photos`, `avatars`, 캐시 `share` | 올리기 전 사진, 공유 이미지 | 없음 | 지움 | 지움 |
| 앱 폴더 오류 보고 파일 | 마지막 비정상 종료 이름 | 기기 | 둠 | 둠 |

정리는 `AccountCleanup.clear(context, deleted)`(설정의 로그아웃, 계정 삭제 화면). 백업·기기 옮기기는 모두 제외(release.md). Room 구조는 `core/database/schemas`에 남긴다(1.0 = 버전 7).

