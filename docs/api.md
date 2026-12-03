# API

앱은 Firestore를 직접 읽고(보안 규칙이 막음), 쓰기는 Cloud Functions 호출형 함수로 합니다. 이 문서가 앱(`core:data`)과 함수(`functions/`) 사이의 약속입니다. 함수를 바꾸면 이 문서를 먼저 고칩니다.

## 공통

| 항목 | 약속 |
| --- | --- |
| 호출 | Firebase SDK의 호출형 함수(`getHttpsCallable("이름")`). 로그인 토큰과 App Check 토큰은 SDK가 붙인다 |
| 리전 | `asia-northeast3`(서울) |
| 로그인 | 모든 함수가 로그인을 요구한다. 없으면 `unauthenticated` |
| id | 문서 id는 Firestore 자동 id 형식(20자 영숫자). 앱이 미리 만든 id를 보내면 서버가 형식을 확인한다 |
| 시각 | ISO 8601 UTC 문자열(`2026-10-29T02:15:00Z`) |
| 값 | 칸 값의 모양은 [db.md](db.md)의 `fields[].value`와 같다. 통화는 최소 단위 정수, 빈 값은 `null` |
| 오류 | Firebase `HttpsError`. `code`는 Firebase 코드, `details.reason`은 아래 표의 이유, `details.items`는 문제가 난 곳 목록 |
| 다시 보내기 | 같은 요청을 다시 보내도 결과가 같다(멱등). 앱은 네트워크 오류 때 그대로 다시 보낸다 |
| 검증 | 앱과 같은 규칙. 기준은 `spec-cases/` JSON이고, 함수 테스트도 같은 파일을 읽는다 |
| 이름 정규화 | 키워드, 키 이름, 타이틀 비교값(`titleKey`)은 저장 전에 `Names.normalize`와 같은 규칙(앞뒤 공백 제거, NFC, 영문 소문자)을 거친다. 서버는 앱이 보낸 값을 다시 정규화한다 |

### 오류 이유

앱은 `details.reason`으로 갈래를 나눕니다. `message`는 예전 앱이 읽던 문자열을 그대로 두는 자리입니다. 앱이 `details.reason`으로 다 옮겨 가면 `message`도 이유와 같게 바꿉니다. 함수는 모두 `functions/src/common.ts`의 `fail()`로 오류를 만듭니다.

| `details.reason` | Firebase `code` | 뜻 | 쓰는 함수 | 예전 `message` |
| --- | --- | --- | --- | --- |
| `unauthenticated` | `unauthenticated` | 로그인하지 않음 | 모두 | |
| `name_empty` | `invalid-argument` | 이름이 비었음 | createProfile, updateProfile | `NameEmpty` |
| `name_too_long` | `invalid-argument` | 이름 30자 초과 | createProfile, updateProfile | `NameTooLong` |
| `bio_too_long` | `invalid-argument` | 소개 150자 초과 | updateProfile | `BioTooLong` |
| `handle_shape` | `invalid-argument` | 아이디 모양이 틀림 | createProfile, updateProfile | `HandleShape` |
| `handle_taken` | `already-exists` | 아이디가 이미 쓰이거나 금지 목록 | createProfile, updateProfile | `HandleTaken` |
| `handle_too_soon` | `failed-precondition` | 아이디를 바꾼 지 30일이 안 됨 | updateProfile | `HandleTooSoon` |
| `profile_exists` | `failed-precondition` | 프로필이 이미 있음 | createProfile | |
| `profile_missing` | `failed-precondition` | 프로필을 아직 만들지 않음 | publishPost | |
| `post_invalid` | `invalid-argument` | 빈 글, 길이·개수 초과, 요청 모양이 틀림 | publishPost, deletePost | |
| `post_missing` | `not-found` | 글이 없음 | publishPost, deletePost | `post_invalid` |
| `invalid_block` | `invalid-argument` | 블록의 값·타이틀·키가 규칙에 맞지 않음. `problem`: `parent_many`(상위 칸 둘 이상이거나 상위 값이 여럿), `refs_many`(블록 칸에 11개 이상), `keyword_empty`·`keyword_long`·`keyword_char`·`keyword_start`, `title_empty`·`title_long`, `key_duplicate`, `field_shape`, `fields_shape` | publishPost, republishBlock, createBlock | |
| `block_exists` | `already-exists` | 그 블록 id가 이미 있음 | createBlock | |
| `block_invalid` | `invalid-argument` | 블록 요청 모양이 틀림 | 블록 함수들 | |
| `block_missing` | `not-found` | 블록이 없음 | 블록 함수들 | `block_invalid` |
| `name_taken` | `already-exists` | 내 블록에 같은 키워드·타이틀이 있음 | publishPost, republishBlock, createBlock | |
| `too_deep` | `failed-precondition` | 상위·하위가 8단계를 넘음(2026-11-14, `MAX_DEPTH`). 상위를 바꾸면 그 기록의 하위 높이까지 센다 | createBlock, republishBlock, publishPost | "더 아래로는 만들 수 없어요(8단계까지)" |
| `parent_cycle` | `failed-precondition` | 상위를 따라 올라가면 이 블록이 다시 나옴(순환). 이번 글의 새 블록끼리도 검사 | publishPost, republishBlock, createBlock | "상위 블록이 이 블록의 하위예요" |
| `block_unavailable` | `permission-denied` | 링크한 블록이 지워졌거나, 비공개이거나, 차단 관계 | publishPost | |
| `not_owner` | `permission-denied` | 남의 글·블록·신고를 고치려 함 | 여러 함수 | |
| `too_many` | `failed-precondition` | 묶음 기록이 500개를 넘어 한 번에 지울 수 없음 | deleteGroup | |
| `email_unverified` | `failed-precondition` | 이메일·비밀번호 가입자가 메일 확인 전에 프로필을 만들려 함(2026-11-12, 에뮬레이터는 검사 안 함). 앱은 확인 화면에서 막으므로 보통 나오지 않음 | createProfile | |
| `invalid_import` | `invalid-argument` | 가져오기 요청 모양이 틀림. `problem`: `levels_shape`(계층 1~8개), `keyword_*`(계층 종류 이름), `fields_shape`(항목 30개까지), `key_bad`, `kind_bad`(text·url·items·percent·number·score·money·date·check만), `key_is_level`(항목 이름이 계층 종류와 같음), `key_duplicate`, `rows_shape`(1~200줄), `row_shape`(경로 길이가 계층 수와 다름) | importBlocks | |
| `share_missing` · `invite_missing` · `member_missing` | `not-found` | 공유 묶음·초대(14일 지나면 없음)·멤버가 없음 | 공유 함수 | |
| `user_missing` | `not-found` | 그 닉네임이 없음(차단 관계도 이것으로 알림) | inviteToShare | "그 닉네임을 찾지 못했어요" |
| `self` · `role_invalid` · `not_root` · `group_single` | `invalid-argument`·`failed-precondition` | 나를 초대함 · 역할이 editor/viewer가 아님 · 맨 위 기록이 아님 · 하위가 없는 기록(홀로)은 공유하지 않음 | inviteToShare | |
| `already_member` | `already-exists` | 이미 멤버 | inviteToShare | |
| `share_full` · `share_limit` · `owner_cannot_leave` | `failed-precondition` | 묶음 20명 넘음 · 한 사람 공유 묶음 50개 넘음 · 주인은 나가지 못하고 끝내기만 | 공유 함수 | |
| `share_viewer` | `permission-denied` | 공유 묶음에서 보기 권한이라 기록을 더하거나 고치지 못함 | createBlock, republishBlock, deleteBlock | "보기 권한이라 기록을 쓸 수 없어요" |
| `rate_limited` | `resource-exhausted` | 한 사람이 너무 자주 부름(아래 "횟수 제한" 표, 2026-11-12). 앱은 "너무 자주 했어요. 잠시 뒤에 다시 해 주세요" | 호출 함수 대부분 | |
| `photo_missing` | `failed-precondition` | 사진이 없거나 내 폴더가 아님 | publishPost | |
| `bad_id` | `invalid-argument` | id 형식이 틀림 | publishPost | |
| `user_invalid` | `invalid-argument` | 차단 요청의 사용자 id가 틀리거나 나 자신 | blockUser, unblockUser | |
| `user_missing` | `not-found` | 사용자가 없음 | blockUser | `user_invalid` |
| `reauth_required` | `failed-precondition` | 계정 삭제 전에 다시 로그인해야 함 | requestAccountDeletion | |
| `not_deleting` | `failed-precondition` | 삭제 요청 중이 아닌데 복구하려 함 | restoreAccount | |
| `deletion_expired` | `failed-precondition` | 30일이 지나 복구할 수 없음 | restoreAccount | |
| `note_required` | `invalid-argument` | 이의 제기 글이 없거나 대상이 틀림 | appealReport | |
| `not_hidden` | `failed-precondition` | 숨겨지지 않은 대상에 이의 제기 | appealReport | |
| `already_appealed` | `already-exists` | 이미 이의를 냄 | appealReport | |

## 함수 목록

| 함수 | 단계 | 하는 일 | 계약 |
| --- | --- | --- | --- |
| `createProfile` | 로그인 | 첫 로그인 때 이름과 아이디. 예시 기록은 넣지 않는다(2026-11-16부터 `seedSamples`) | 아래 |
| `seedSamples` | 연결 화면 | 관심사 예시 기록 넣기(2026-11-16). 입력 `{ sets: ["travel"|"food"|"baby"|"book"|"run"|"home", …] }`, 모르는 키는 버림, 이미 넣은 묶음은 건너뜀. 비공개. 돌려줌 `{ added, firstId }`(처음 고른 관심사의 맨 위 기록). `users/{uid}/private/meta.sampledSets`에 더함. 1분 5번, 하루 20번 | `sample.ts` |
| `publishPost` | 2 작성 | 글 발행과 다시 발행 | 아래 |
| `deletePost` | 3 글 상세 | 글 삭제와 연쇄 | 3단계에서 |
| `createBlock` | 10 연결 화면 | 글 없이 블록 만들기(블록 만들기, 하위 블록 추가) | 아래 |
| `importBlocks` | 연결 화면 | CSV 가져오기(2026-11-13, 계층 열). 아래 | 아래 |
| `inviteToShare` · `respondShare` · `cancelShareInvite` · `setShareRole` · `removeShareMember` · `leaveShare` · `endShare` | 연결 화면 | 공유 묶음(2026-11-13). 아래 | 아래 |
| `renameRecord` | 연결 화면 | 종류·타이틀 바꾸기(2026-11-14). 입력 `{ blockId, keyword, title, all }`. all이면 같은 기록(쓴 사람·종류·타이틀·상위가 같은 것, 띄어쓰기·대소문자 무시) 모두. 종류가 바뀌면 새 종류 아카이브 번호를 오래된 것부터 다시 매기고, 이름 표는 가장 최근 기록, 링크한 글 요약도 고친다. 권한은 republishBlock과 같다. 500개 넘으면 `too_many`. 1분 20번·하루 300번. 돌려줌 `{ changed, keyword, title }` | |
| `reviewShopSubmission` | 꾸미기 샵 | 토큰 신청 승인/거절(2026-11-23). 운영자만(`SHOP_OPS_UIDS`). 입력 `{ id, approve, rejectReason? }`. 승인 시 `shopListings` 생성·Storage `shop/public/{listingId}.jpg` 복사·submission `approved`. 거절 시 status·reason. 돌려줌 `{ ok, listingId? }` | `shop.ts` |
| `reportShopListing` | 꾸미기 샵 | 승인 리스팅 신고(2026-11-23). 입력 `{ listingId, reason, note? }`. `reports`에 `target.kind=shopListing`, listing 삭제, submission `removed`. 본인 작품 신고 불가(`self`) | `shop.ts` |
| `moveSameRecords` | 연결 화면 | 같은 기록 모두 옮기기(2026-11-16). 입력 `{ blockId, fromParentId }`: blockId는 republishBlock으로 상위를 이미 바꾼 기록, fromParentId는 바꾸기 전 상위(없었으면 null). 쓴 사람·종류·타이틀이 같고 상위가 fromParentId인 다른 기록의 상위 칸과 `parentId`를 blockId와 같게, 공유 묶음 안팎도 같이(밖으로 나가면 "멤버만"은 비공개). 순환이나 단계 한도에 걸리면 그 기록은 건너뛴다. 500개까지(`too_many`). 돌려줌 `{ moved, skipped }` | 고칠 권한은 republishBlock과 같다 |
| `republishBlock` | 4, 10 | 블록 다시 발행(원자 보기의 편집) | 아래 |
| `setBlockVisibility` | 4 | 블록 공개 바꾸기 | 4단계에서 |
| `deleteBlock` | 4 | 블록 삭제와 연쇄. 이 블록을 상위로 둔 내 블록들의 상위 칸은 확인 안 됨(글자만)으로 바꾸고 `parentId`를 비움 | 4단계에서 |
| `deleteGroup` | 연결 화면 | 묶음(상위·하위로 추가한 기록)의 내 기록 모두 삭제(2026-11-12). 입력 `{ coreId, preview?, subtree? }`, 묶음 안 어느 기록이든 맨 위로 올라가 전체. `subtree`(2026-11-16)면 올라가지 않고 coreId와 그 아래만(공유 묶음 주인이면 멤버 기록까지, 공유 자체는 맨 위를 지울 때만 없앰). 아래부터 기록마다 deleteBlock과 같은 정리(글에서 빼기, 이름 표, 버전, 사진, 삭제 요청). 50개씩 나눠 쓰고, 멈추면 다시 불러 남은 것만. 500개 넘으면 `too_many`. 묶음 이름도 지움. 돌려줌 `{ coreId, deleted, foreignLinkCount }` | 아래 |
| `searchToken` | 6 검색 | 검색 엔진용 사용자별 토큰(1시간) | [search.md](search.md) |
| `searchPlace` | 2 작성 (장소 자료형) | 카카오 "키워드로 장소 검색"을 대신 부름. **첫 쪽에 결과가 없거나 카카오가 실패하면 구글 Places "Text Search (New)"로 한 번 더**(2026-11-22, 해외 등. 한국어 이름, 좌표 있으면 50km bias, 다음 쪽 없음). 구글 장소 id는 `g:` + id. 키는 함수 비밀값 `KAKAO_REST_KEY`·`GOOGLE_MAPS_KEY` | 아래 |
| `staticMap` | 장소 보기 (동네 카드 지도) | 카카오 "정적 지도"를 대신 받아 Storage `staticmaps/`에 저장, 같은 핀이면 저장본. **핀이 하나라도 한국 밖이면 구글 Static Maps**(2026-11-22, 640까지). 키는 `KAKAO_REST_KEY`·`GOOGLE_MAPS_KEY` | 아래 |
| `updateProfile` | 7 계정 | 이름·아이디·사진·소개 | 7단계에서 |
| `requestAccountDeletion` | 7 | 계정 삭제 요청(30일 유예) | 7단계에서 |
| `restoreAccount` | 7 | 30일 안에 삭제 요청 취소 | 7단계에서 |
| `blockUser`, `unblockUser` | 8 차단 | 차단과 해제. 차단하면 양쪽 팔로우를 함께 지운다 | 8단계에서 |
| `appealReport` | 8 신고 | 숨겨진 내 글·블록·댓글·프로필에 이의 한 번 | 8단계에서 |

좋아요·댓글·담기·팔로우·신고는 앱이 문서를 직접 쓰고(보안 규칙이 검사), 수 집계·알림·신고 판단은 트리거 함수가 합니다. 차단은 `blockUser` 함수로 합니다. 차단하면 상대가 나를 팔로우한 문서도 지워야 하는데, 그 문서는 앱이 지울 수 없기 때문입니다. 트리거는 앱과의 약속이 아니므로 여기에 적지 않습니다.

## createBlock

글 없이 블록 하나를 만듭니다(2026-11-09). 연결 화면의 **블록 만들기**(상단 바 `+`)와 블록 시트의 **하위 블록 추가**가 부릅니다.

**요청**

| 칸 | 모양 | 규칙 |
| --- | --- | --- |
| blockId | string | 앱이 만든 새 id. `/` 없이 64자까지. 이미 있으면 `block_exists` |
| keyword | string | 키워드 규칙(20자, 띄어쓰기·`# @ , :` 없음. 숫자로 시작하거나 숫자만이어도 됨, 2026-11-11). `keyword_start`는 더 이상 쓰지 않는다 |
| title | string | 비지 않게, 40자까지 |
| fields | array<{key, type, value}> | 30개까지, 키는 블록 안에서 하나. 상위 칸 하나, 블록 칸은 10개까지 |
| visibility | `public` \| `private` | 생략하면 `public` |
| asRecord | boolean | 생략하면 false. true면 같은 키워드·타이틀이 있어도 **같은 기록**으로 새 블록을 만든다(2026-11-10) |
| recordedAt | number(ms) | 생략 가능(2026-11-17). 언제. 규칙은 setRecordedAt과 같음 |
| planStatus | `planned` \| `held` \| `done` | 생략 가능(2026-11-17). 규칙은 setPlanStatus와 같음 |
| subtitle | string | 생략 가능(2026-11-17). 요약. 규칙은 setSubtitle과 같음, 빈 글이면 적지 않음 |

**하는 일.** 같은 키워드·타이틀이 있으면 `name_taken`(`asRecord`면 묻지 않고 만든다). `blockNames`는 그 이름의 가장 최근 블록을 가리키고, 지우거나 이름을 바꿀 때는 그 블록을 가리킬 때만 지운다. 링크 칸(블록, 상위)은 가리킨 블록을 읽어 확인하고(상위는 내 블록만, 블록은 내 블록이나 남의 공개 블록), 못 읽으면 글자만 남깁니다. 상위를 따라 올라가 순환이면 `parent_cycle`. 아카이브 번호를 받고, `blockNames`를 예약하고, 그 키워드의 양식을 이 블록의 칸 구성으로 덮어씁니다. 글에 들어가지 않았으므로 `listable`은 false, `originPostId`는 null, 링크 수는 0입니다.

**응답.** `{blockId, archiveNo, meta: true}`. `meta: true`면 언제·상태·요약을 이미 적었다(2026-11-17). 앱은 `meta`가 없으면(예전 서버) setRecordedAt·setPlanStatus·setSubtitle을 **함께** 부른다.

**빠르게(2026-11-17).** 횟수 제한·블록 있음·이름 표 읽기를 함께 하고, 같은 블록 문서(상위 등)는 한 번만 읽는다(링크 확인·공유 묶음·순환·단계 검사가 같은 상위를 본다). 앱의 발행은 함수를 네 번 차례로 부르던 것을 한 번으로.

## republishBlock

**요청.** `{blockId, title?, fields?}`. 칸을 보내면(2026-11-09) 발행과 같이 정리합니다: 링크 칸 확인(위와 같음), 상위 칸 하나·블록 칸 10개 검사(`invalid_block`), 순환 검사(`parent_cycle`), `parentId` 갱신, 양식 덮어쓰기. 타이틀이 바뀌면 `blockNames`를 옮기고(겹치면 `name_taken`), 버전을 하나 올리고 이전 판을 `versions`에 남깁니다(최근 5판).

**응답.** `{blockId, version, title}`

## staticMap

(2026-11-18) 장소 보기 동네 카드의 지도 썸네일.

| 항목 | 내용 |
| --- | --- |
| 요청 | `{ markers: [{x, y}], width?, height? }`. 핀 1–5개(경도 120–135, 위도 30–45만, 넘으면 앞 5개), 크기 160–1024 × 120–512(기본 640×240) |
| 동작 | 열쇠 = 좌표(소수 5자리)·크기의 sha256 앞 32자. Storage `staticmaps/{열쇠}.png`가 있으면 그것, 없으면 카카오 `GET /v2/maps/staticmap`(`scale=2`, png, 핀마다 `markers=location:x,y`)을 받아 저장 |
| 응답 | `{ key, png }`(png는 base64) |
| 오류 | `static_map_invalid`, `static_map_rate_limited`(새로 받는 것만 1분 20번), `static_map_quota`(카카오 400·429: 하루 무료 1,000번 초과 등), `static_map_unavailable` |
| 앱 | `PlaceSearch.staticMap`(서버 모드만, 그 밖에는 null) → 실패하면 썸네일 칸을 접는다. 켜져 있는 동안 메모리에 기억 |
| 숫자 핀 (2026-11-30) | 요청에 `numbered: true`면 핀 없이 **가운데·축척만** 정한 지도를 받고(카카오 `center=x,y&level=L`, 구글 `center=lat,lng&zoom=z`), 응답에 `pins: [{x, y}]`(요청 크기 기준 이미지 논리 px, 왼쪽 위 0, `markers` 순서)를 더한다. 축척: 핀을 모두 담는 가장 자세한 단계(여백 좌우 28, 위 34, 아래 14px). 구글은 웹 메르카토르로 정확히, 카카오는 레벨 3 = 1m/px(한 단계마다 두 배, `KAKAO_M_PER_PX_L3`)로 계산. 열쇠 끝에 `|n`. 핀 하나 하나가 한국 안이면 카카오, 하나라도 밖이면 카드 전체를 구글 |

## searchPlace

장소 자료형의 검색(2026-11-05 제안). 앱이 카카오 키를 갖지 않도록 서버가 대신 부른다.

요청:

| 필드 | 타입 | 필수 | 뜻 |
| --- | --- | --- | --- |
| query | string | 예 | 검색어. 앞뒤 공백 제거, 2–40자 |
| x, y | number | 아니오 | 내 위치(경도, 위도). 있으면 가까운 순 |
| page | int | 아니오 | 1–45, 기본 1 |

응답: `{ places: [{ id, name, category, address, area, x, y, url }], hasMore }`. 한 쪽에 15곳. `address`는 도로명 주소, 없으면 지번 주소. `area`는 지번 주소의 시·구·동(번지 뺌, 동네 필터·표시용). `url`은 카카오맵 장소 페이지.

| 규칙 | 내용 |
| --- | --- |
| 카카오 호출 | `GET https://dapi.kakao.com/v2/local/search/keyword.json`, 헤더 `Authorization: KakaoAK {키}`. 키는 Functions 비밀값 `KAKAO_REST_KEY` |
| 캐시 | 같은 (query, 반올림한 x·y, page)는 10분 동안 저장한 결과를 준다 |
| 사용량 | 한 사람 1분 30번. 넘으면 `resource-exhausted` / `place_rate_limited`. 카카오가 429면 `resource-exhausted` / `place_quota` |
| 로그인 | 필요 |

오류(`details.reason`): `place_query_invalid`(검색어 모양), `place_rate_limited`, `place_quota`, `place_unavailable`(카카오 오류·연결).

## createProfile

첫 로그인 뒤 `users/{uid}`가 없으면 앱이 이름·아이디 화면을 띄우고 이 함수를 부릅니다.

**요청**

```json
{ "name": "줄리", "handle": "julie_kim" }
```

| 필드 | 규칙 |
| --- | --- |
| `name` | 앞뒤 공백 제거 후 1–30자 |
| `handle` | `^[a-z0-9_]{3,20}$`. `@` 없이. 금지 목록(`admin`, `arch`, `support` 등)에 있으면 `handle_taken` |

**처리** (트랜잭션 하나)

1. `users/{uid}`가 이미 있으면: 같은 아이디면 처음과 같은 응답을 돌려주고 끝(다시 보낸 요청), 다른 아이디면 `profile_exists`.
2. `handles/{handle}`가 있으면 `handle_taken`.
3. `handles/{handle}` = `{uid, reservedAt}`, `users/{uid}` = `{name, handle, photoPath: null, bio: "", followerCount: 0, followingCount: 0, publicPostCount: 0, state: "active", createdAt}`, `users/{uid}/private/meta` = `{allPostCount: 0, recentSearches: [], notify: 모든 종류 true, handleChangedAt: null, deleteRequestedAt: null}`.

보안 규칙이 앱의 `users`, `users/{uid}/private`, `handles` 쓰기를 막아 두었으므로 이 함수가 유일한 생성 경로입니다. `handleChangedAt`을 비워 두는 것은, 가입 직후 아이디를 한 번 바로 바꿀 수 있게 하려는 것입니다("30일에 한 번"은 첫 변경부터 셈).

**응답**

```json
{ "uid": "u_julie", "handle": "julie_kim" }
```


## publishPost

새 글 발행과 내 글 다시 발행이 같은 함수입니다. 작성 화면 쪽 흐름은 [composer.md](composer.md)의 "저장과 발행"에 있습니다.

**요청**

```json
{
  "postId": "Xk2pQ9…",
  "title": "비 오는 저녁, 글렌그란트 15년",
  "body": "첫 잔은 물 없이…",
  "visibility": "public",
  "frames": [
    { "photo": "users/u_julie/posts/Xk2pQ9…/0.jpg" },
    { "block": "Bn81aZ…" },
    { "block": "Hq3mW0…" }
  ],
  "blocks": [
    { "id": "Bn81aZ…", "keyword": "시음", "title": "글렌그란트 15년",
      "fields": [
        { "key": "노즈", "type": { "kind": "items" }, "value": ["복숭아", "자두"] },
        { "key": "점수", "type": { "kind": "score", "max": 5 }, "value": 4.5 },
        { "key": "가격", "type": { "kind": "money", "code": "KRW" }, "value": 89000 }
      ] }
  ]
}
```

| 필드 | 뜻 |
| --- | --- |
| `postId` | 앱이 작성 화면을 열 때 만든 id. 수정이면 그 글의 id |
| `body` | 문법이 빠진 일반 문장. `\@`, `\#`는 그대로 둔다 |
| `frames` | 장 줄 순서. `{photo: Storage 경로, caption?: 사진 캡션(40자, 한 줄)}` 또는 `{block: blockId}` |
| `blocks` | 이 글에서 새로 발행하거나 다시 발행한 내 블록의 내용. 링크만 한 기존 블록은 넣지 않는다 |
| `blocks[].fields[]` 블록 자료형 | `type: {kind: "block"}`, `value: {label, blockId?}`. 서버가 `blockId`의 블록을 읽어 있고 공개이거나 내 것이면 `keyword`·`title`·`ownerId`를 원본에서 채우고, 아니면 `blockId`를 빼 확인 안 된 블록으로 저장한다(오류 아님, 2026-11-06) |
| `blocks[].forkOf` | (선택) 남의 블록을 복사해 고친 새 블록이면 원작 블록 id. 원작이 없거나 남의 비공개면 `block_unavailable`. 서버가 블록 문서에 `forkOf: {blockId, ownerId}`를 처음 발행 때만 적는다(2026-11-05) |
| `blocks[].asRecord` | (선택) true면 내 블록에 같은 키워드·타이틀이 있어도 `name_taken` 없이 같은 기록으로 새 블록을 만든다(2026-11-10) |

`blocks`의 id는 모두 `frames`에도 있어야 합니다. 양식에 더할 새 키는 보내지 않습니다. 서버가 블록 내용과 내 양식을 비교해 계산합니다.

요청의 장 줄 모양(`{photo}`, `{block}`)은 보내는 모양입니다. 서버는 [db.md](db.md)의 `posts.frames` 모양(`{kind: "photo", path, caption?}`, `{kind: "block", blockId, summary}`)으로 바꿔 저장합니다.

**처리** (트랜잭션 하나. 전부 되거나 전부 안 됨)

1. `users/{uid}`가 있고 `state`가 `active`인지 확인한다(아니면 `profile_missing`). `postId`와 모든 `blockId`의 형식을 확인한다.
2. `posts/{postId}`가 있으면 작성자가 나인지 확인한다(아니면 `not_owner`). 있으면 다시 발행, 없으면 새 글.
3. 글 검사: 제목·본문·사진·블록이 모두 비면 안 됨, 사진 10장·블록 20개, 같은 블록 두 번 안 됨, 길이.
4. 사진: 경로가 `users/{uid}/posts/{postId}/` 아래이고 파일이 있는지.
5. `blocks`의 블록마다 값·타이틀·키를 검사한다. 그다음 `blocks/{id}` 상태에 따라:

   | `blocks/{id}` | 처리 |
   | --- | --- |
   | 없음 | 새로 만든다. `titleKey` = 정규화한 타이틀. `blockNames/{uid}_{keyword}_{titleKey}` 예약(`/`는 퍼센트 인코딩, 있으면 `name_taken`). 공개 값은 글을 따름, `listable`도 같은 규칙으로, `originPostId` = 이 글, `version` = 1, 링크 수 0, `archiveNo` = `users/{uid}/archive/{키워드}.lastArchiveNo` + 1(문서가 없으면 1). 번호는 키워드마다 트랜잭션으로 받는다(동시 발행에도 겹치지 않음, 발행이 뒤에서 실패하면 번호가 하나 빌 수 있음). 한 글에 같은 키워드 새 블록이 여럿이면 장 줄 순서로 매긴다. 다시 발행하면 원래 번호를 그대로 둔다 |
   | 있고 내 것 | 다시 발행. 이전 판을 `versions`에 남기고 `version` +1. 타이틀이 바뀌면 예약을 바꾼다 |
   | 있고 남의 것 | `not_owner` |

6. `blocks`에 없는 `frames`의 블록은 링크만 한다. 내 블록이거나, 남의 블록이면 공개이고 `normal`이고 차단 관계가 아니어야 한다(아니면 `block_unavailable`). 내 비공개 블록을 공개 글에 넣으면 그 블록을 공개로 바꾸고 `listable`도 다시 계산한다.
7. `posts/{postId}`를 쓴다: 작성자 요약, 제목, 본문, 장 줄과 블록 요약, `keywords`, 공개, `listable`. 새 글이면 수 0, `publishedAt` = 지금.
8. `links`를 지금 장 줄에 맞게 다시 쓴다. 빠진 장의 링크는 지우고, `publishedHere`는 이 글에서 처음 만든 블록만 참.
9. 양식: 이 글에서 새로 발행하거나 다시 발행한 블록의 키워드마다 `users/{uid}/templates/{키워드}`를 그 블록의 키와 자료형(그 순서)으로 덮어쓴다. 양식은 그 키워드의 가장 최근 블록이다(2026-11-03). 한 글에 같은 키워드 블록이 여럿이면 장 줄에서 뒤에 있는 것.
10. 새 글이면 `publicPostCount`(공개일 때), `allPostCount`를 올린다. 다시 발행에서 공개가 바뀌면 `publicPostCount`를 맞춘다.

트랜잭션이 끝난 뒤의 일은 이 함수가 하지 않고 트리거가 합니다: 블록의 `ownerViewLinkCount`·`foreignLinkCount` 다시 세기, 검색 문서 갱신([search.md](search.md)), 남의 블록을 링크했으면 그 주인에게 알림. 장에서 빠진 사진 파일은 지우지 않고 매일 정리 함수가 글에 없는 파일을 지웁니다.

**응답**

```json
{ "postId": "Xk2pQ9…", "publishedAt": "2026-10-29T02:15:00Z", "created": true }
```

`created`는 새 글이면 참, 다시 발행이면 거짓입니다. 같은 요청을 다시 보내면 두 번째는 다시 발행으로 처리되고 결과는 같습니다.

**오류**

| `details.reason` | `details.items` | 앱이 하는 일 |
| --- | --- | --- |
| `invalid_block` | `[{blockId, key, problem}]` | 그 블록을 펼치고 틀린 칸 표시 |
| `name_taken` | `[{blockId, existingBlockId}]` | 같은 이름 묻기 |
| `parent_cycle` | `[{blockId}]` | 그 블록의 상위 칸에 오류 표시 |
| `block_unavailable` | `[{blockId}]` | 그 장을 표시하고 빼기를 권함 |
| `photo_missing` | `[{path}]` | 그 사진을 다시 올림 |
| `post_invalid` | `[{problem}]` | 문제 표시 |
| `not_owner` | `[{postId 또는 blockId}]` | 오류 문구, 작성 화면 닫음 |
| `bad_id` | `[{id}]` | 앱 버그. 오류 문구 |
| `profile_missing` | — | 이름·아이디 화면으로 |
| `unauthenticated` | — | 로그인 화면으로. 작성 중인 글은 임시글에 남김 |


## importBlocks (2026-11-13)

CSV 가져오기(명세 "CSV 가져오기·내보내기"). 앱이 CSV를 읽고 자료형을 정해 보낸다. 서버는 계층을 위에서부터 찾거나 만든다.

입력

```json
{
  "levels": ["위스키", "계열", "지역", "증류소", "위스키명"],
  "fields": [{ "key": "NCF", "type": { "kind": "check" } }, { "key": "ABV", "type": { "kind": "percent" } }],
  "rows": [{ "path": ["싱글몰트", "스카치", "아일라", "라프로익", "라프로익 10년"], "values": [false, 40], "at": 1767225600000 }]
}
```

| 항목 | 규칙 |
|---|---|
| `levels` | 계층 종류, 왼쪽이 부모. 1~8개, 키워드 규칙 |
| `fields` | 항목 열. 30개까지. 자료형은 text·url·items·percent·number·score(max 5·6·10·100, 아니면 5)·money(code 세 글자, 없으면 KRW)·date·check |
| `rows[].path` | 계층 칸 타이틀(40자까지). 빈 칸이면 그 단계를 건너뛴다. 값이 있는 가장 오른쪽 칸이 마지막 단계. 칸이 `{ keyword, title }`이면 그 칸만 그 종류(CSV 칸 `@종류 타이틀`). 상위 종류가 항목 이름과 같으면 그 줄은 `key_is_level` |
| `rows[].values` | `fields` 순서의 값. 저장 모양 그대로(check는 true/false, items는 글자 목록, date는 `2026-10-03`·`2026/10/03`). `null`·`""`이면 그 줄에서 뺌 |
| `rows[].at` | 선택. 언제(밀리초, 2000년~지금+1년). 블록 `recordedAt` |
| 위 단계 | 같은 상위 아래 같은 종류·타이틀(띄어쓰기 무시, 소문자)이 이번 가져오기나 이미 있는 내 기록에 있으면 다시 쓴다. 이미 있는 것이 여럿이면 하위가 있는 것 |
| 마지막 단계 | 항상 새 블록(상위 칸 + 항목). 같은 이름이 있으면 같은 기록으로 추가(`merged`로 셈) |
| 만든 블록 | createBlock과 같은 모양, 공개, `listable: false`, `importedAt`. `createdAt`은 파일 순서대로 1ms씩. 이름 표는 가장 최근 블록. 양식은 마지막 단계 종류마다(상위 칸 + 항목 칸) |
| 줄 문제 | 그 줄만 건너뜀: `path_empty`, `title_long`, `value_bad`(+`key`), `time_bad` |

돌려줌 `{ created, reused, merged, skipped: [{ row, reason, key? }], rootIds }`. `row`는 1부터(열 이름 줄 빼고). `rootIds`는 만든 블록들의 맨 위 기록(이미 있는 기록이면 그 id) — 앱이 끝나고 그 묶음 탭을 연다. 여러 배치로 나눠 써서 중간에 실패하면 앞부분은 남는다.

## 공유 묶음 (2026-11-13)

명세 "공유 묶음". 묶음 하나(맨 위 기록과 그 아래 추가한 기록)를 여럿이 같이 기록한다. 데이터는 db.md `shares`.

| 함수 | 입력 | 하는 일 |
|---|---|---|
| `inviteToShare` | `{ rootId, handle, role }` | 주인만. `rootId`는 상위가 없고 하위가 있는 내 기록. 처음이면 `shares/{rootId}`를 만들고 묶음의 내 기록에 `shareId`를 적는다(끝난 공유면 다시 연다). 닉네임(`@` 빼고 소문자)으로 찾아 `pending`과 `users/{uid}/shareInvites/{rootId}`를 쓴다. 이미 대기 중이면 역할만 바꾼다. 돌려줌 `{ rootId, invitee, role }` |
| `respondShare` | `{ rootId, accept }` | 받은 사람. 초대를 지우고, 수락이면 `members`·`memberIds`에 넣는다. 돌려줌 `{ rootId, accepted, role }` |
| `cancelShareInvite` | `{ rootId, uid }` | 주인. 대기 중 초대 취소 |
| `setShareRole` | `{ rootId, uid, role }` | 주인. 멤버 역할 editor↔viewer |
| `removeShareMember` | `{ rootId, uid }` | 주인. 그 사람이 쓴 기록은 묶음에 남고 "멤버만"은 비공개 |
| `leaveShare` | `{ rootId }` | 멤버. 위와 같이 남는다. 주인은 `owner_cannot_leave` |
| `endShare` | `{ rootId }` | 주인. `ended: true`, 멤버·초대 비움, 모든 "멤버만" 기록은 비공개. 주인은 남은 기록을 계속 본다 |

기록 함수의 바뀐 점:

| 함수 | 공유 묶음에서 |
|---|---|
| `createBlock` | 상위 칸이 내가 주인·편집인 공유 묶음의 기록이면 확인된 상위가 되고(전에는 내 기록만), 새 기록은 `shareId`를 물려받고 공개 범위 `members`. 보기 권한이면 `share_viewer` |
| `republishBlock` | 쓴 사람(보기로 바뀌면 못 함) 또는 공유 주인. 주인이 남의 기록을 고치면 사진은 그대로, 이름 표는 쓴 사람 것, 양식은 쓰지 않음. 상위를 바꿔 묶음 안으로 들어가면 `shareId`·`members`, 밖으로 나가면 `shareId`를 지우고 "멤버만"은 비공개 |
| `deleteBlock` | 쓴 사람 또는 공유 주인. 다른 멤버의 하위도 상위를 떼고 묶음에서 뺀다 |
| `setBlockVisibility` | `members`는 `shareId`가 있는 기록만 |
| `deleteGroup` | 공유 주인이면 멤버 기록까지 모두 지우고 `shares` 문서와 대기 초대도 지운다 |

알림은 아직 보내지 않는다(알림 화면이 추후 업데이트). 받은 초대는 앱이 `users/{uid}/shareInvites`를 읽어 연결 화면 띠로 보인다.

## setRecordedAt (2026-11-11)

언제 바꾸기. 회차 줄 점을 꾹 눌러 고친다.

| 입력 | 타입 | 설명 |
| --- | --- | --- |
| blockId | string | 내 블록 |
| at | number | 밀리초. 2000-01-01부터 지금 + 1년까지 |

**하는 일.** 내 블록인지 보고 `recordedAt`(Timestamp)과 `updatedAt`을 적는다. 범위 밖이면 `invalid_block`(key `recordedAt`, problem `time_bad`). 돌려주는 값: `{ blockId, recordedAt }`.

## setRecordedAt 기간 끝 (2026-11-30)

`setRecordedAt`에 `end`(밀리초)를 함께 보내면 기간 끝 `recordedEnd`(Timestamp)도 적는다. `end`가 `null`·`0`이면 끝을 지운다(한때). `end`를 아예 보내지 않으면 끝은 그대로(예전 앱). 끝이 시작보다 앞서거나 시작 + 1년을 넘으면 `invalid_block`(key `recordedEnd`, problem `time_bad`). 돌려주는 값에 `recordedEnd`.

## setPlanStatus (2026-11-16)

계획 상태만 바꾸기. 새 기록·편집의 상태 칩, 또는 하위 줄 상태 드롭. 요약은 [setSubtitle](#setsubtitle-2026-11-16).

| 입력 | 타입 | 설명 |
| --- | --- | --- |
| blockId | string | 내 블록 |
| status | string | `planned` `held` `done` |

**하는 일.** 내 블록인지 보고 `planStatus`·`updatedAt`을 적는다. 상태 잘못이면 `invalid_block`(key `planStatus`, problem `status_bad`). 돌려주는 값: `{ blockId, planStatus }`.

## setSubtitle (2026-11-16)

요약(타이틀 아래 짧은 정보) 바꾸기. 상태와 무관. 새 기록·편집의 요약 칸. 저장 칸 이름은 `subtitle`.

| 입력 | 타입 | 설명 |
| --- | --- | --- |
| blockId | string | 내 블록 |
| subtitle | string | 요약(40자). 빈 값이면 지움 |

**하는 일.** 내 블록인지 보고 `subtitle`·`updatedAt`을 적고 예전 `planNote`는 지운다. 길거나 글자가 아니면 `invalid_block`(key `subtitle`, problem `subtitle_long`/`subtitle_bad`). 돌려주는 값: `{ blockId, subtitle }`.

## setBody (2026-11-30)

본문(기록마다 긴 글 하나) 바꾸기. 새 기록·편집의 `본문` 칸, 붙여넣기. 저장 칸 이름은 `body`. 새 기록은 createBlock 뒤에 따로 부른다(본문을 적었을 때만).

| 입력 | 타입 | 설명 |
| --- | --- | --- |
| blockId | string | 내 블록 |
| body | string | 본문(글자와 줄바꿈만, 5,000자). 빈 값이면 지움 |

**하는 일.** 내 블록인지 보고 줄바꿈을 `\n`으로 맞추고, 빈 줄 셋 이상은 둘로, 앞뒤 공백을 지운 뒤 `body`·`updatedAt`을 적는다. 길거나 글자가 아니면 `invalid_block`(key `body`, problem `body_long`/`body_bad`). 돌려주는 값: `{ blockId, body }`.

## setPublicLink (2026-12-01)

주인만. 입력 `{ blockId, on: boolean, children: boolean }`. 켜면 블록 `publicLink {token, children, at}`와 `publicLinks/{token}`을 쓰고 `{ blockId, token, children, url }`, 끄면 둘 다 지우고 `token: null`. 오류: `unauthenticated`, `block_invalid`, `block_missing`, `not_owner`, `rate_limited`(분 20·하루 300).

## publicRecord (2026-12-01, HTTP)

호스팅 `/r/{token}/` rewrite. GET은 공개 페이지 HTML(명세 share.md `링크로 공개`), POST `/r/{token}/report/`(form `reason`, `note`)는 `reports`에 쓰고 같은 페이지에 `신고를 받았어요`. 없는·꺼진·가린 기록은 404 페이지. 앱이 부르지 않는다.

## 알림 트리거 (2026-12-03, notices.ts)

`noticeShareInvite`(users/{uid}/shareInvites 생성), `noticeShareRecord`(blocks 생성, shareId 있을 때 쓴 사람 말고 멤버에게, 묶음·날마다 한 줄 `shareRecord_{shareId}_{yyyyMMdd}`, 푸시 10분 간격), `noticeShareJoined`(shares 수정, memberIds가 늘면 주인에게). `judgeReport`가 가리면 `Report`. 모두 `notice()`로 알림함 + 푸시(설정과 토큰을 봄, 무효 토큰은 지움).

## 횟수 제한과 App Check (2026-11-12)

모든 호출 함수는 `common.ts`의 `callable()`로 만든다. 리전(서울)과 App Check를 한곳에서 정한다.

| 항목 | 내용 |
|---|---|
| App Check | 처음엔 지켜보기(`ENFORCE_APP_CHECK = false`): 토큰 없는 호출도 받고 `app_check_missing` 경고 로그만 남긴다(에뮬레이터는 남기지 않음). 운영 로그에서 정상 앱 요청에 경고가 없으면 `true`로 바꿔 다시 배포한다. 그 뒤 토큰 없는 호출은 `unauthenticated` |
| 고침 (2026-11-13) | createBlock·republishBlock·setBlockVisibility·deleteBlock·setRecordedAt·publishPost·deletePost의 횟수 제한이 `throw` 뒤 같은 `if` 안에 있어 **한 번도 실행되지 않았다**. 밖으로 옮기고, 같은 실수를 잡는 테스트(`ratelimit.test.ts`)를 더함. 다시 배포해야 적용된다 |
| 횟수 제한 | `ratelimit.ts`. `rateLimits/{uid}` 문서 하나에 동작마다 창별 {start, count}를 트랜잭션으로 센다(고정 창, 막힌 호출은 세지 않음). 넘으면 `resource-exhausted` / `rate_limited` |
| 댓글 | 앱이 직접 쓰므로 `countComment` 트리거가 센다. 넘으면 그 댓글을 지운다(`uncountComment`가 수를 되돌림) |

| 동작 | 1분 | 하루 |
|---|---|---|
| createBlock | 20 | 500 |
| republishBlock · setBlockVisibility · setRecordedAt | 30 | 1,000 |
| setPlanStatus · setSubtitle · setBody | 60 | 2,000 |
| deleteBlock | 30 | 500 |
| deleteGroup | 3 | 20 |
| inviteToShare | 10 | 50 |
| respondShare | 20 | 200 |
| cancelShareInvite · setShareRole · removeShareMember · leaveShare · endShare (`shareManage`) | 20 | 300 |
| importBlocks | 6 | 30번, 그리고 **줄 수로 하루 1,000줄**(`importRows`, 한 번에 줄 수만큼 셈) |
| publishPost | 5 | 50 |
| deletePost | 20 | 300 |
| 댓글(트리거) | 10 | 200 |
| updateProfile | 10 | 100 |
| createProfile · requestAccountDeletion · restoreAccount · appealReport | 5 | 20 |
| blockUser · unblockUser | 20 | 200 |
| searchPlace | 30 (함수 안 메모리, 예전 그대로) | |
