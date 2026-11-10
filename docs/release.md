# 배포 전 점검표

2026-11-10 기준. 저장소 상태를 보고 정리했다. 끝낸 항목은 `[x]`로 바꾼다.

## 1. 지금 막힌 것 (배포 전에 반드시)

| | 항목 | 지금 | 할 일 |
| --- | --- | --- | --- |
| [ ] | 쌓인 앱 코드 빌드·커밋 | 키·값 입력 도움, 통화·만점 판, 종류 색, 오류 위치, 시트 × 등이 빌드 전 | Mac에서 `./gradlew assembleDebug testDebugUnitTest :core:domain:test :core:model:test --continue` 통과 뒤 커밋 |
| [ ] | `cffb7b4` 확인 | 빌드 없이 커밋됨 | 위 빌드로 함께 확인 |
| [ ] | 보안 규칙 테스트 | 종류 색 규칙 추가, 테스트 미실행 | `cd rules-test && npm run emulate` |
| [ ] | 정리 | `app/123google-services.json`, `design/`, `build.log`가 커밋 안 된 채 있음 | 지우거나 `.gitignore`에 |

## 2. Firebase 운영 프로젝트 (`prod` = `arch-d5077`)

| | 항목 | 할 일 |
| --- | --- | --- |
| [ ] | 요금제 | Cloud Functions·Storage는 **Blaze** 필요. 예산 알림 설정 |
| [ ] | Firestore | 서울(`asia-northeast3`), 프로덕션 모드인지 확인 |
| [ ] | 규칙·인덱스 | `firebase deploy --only firestore:rules,firestore:indexes,storage --project prod` |
| [ ] | 함수 | `firebase deploy --only functions --project prod` (리전 `REGION` 확인) |
| [ ] | 비밀값 | `firebase functions:secrets:set KAKAO_REST_KEY`, Meilisearch 키들(마스터·검색 전용) |
| [ ] | 인증 | 이메일/비밀번호 로그인 켜기, 비밀번호 재설정 메일 문구·발신 주소 |
| [ ] | App Check | 아직 없음. Play Integrity로 함수·Firestore·Storage 보호 권장 |
| [ ] | 백업 | Firestore 예약 백업(PITR 또는 내보내기) |
| [ ] | 모니터링 | 함수 오류 알림(Cloud Monitoring), 사용량 대시보드 |

## 3. 검색 (Meilisearch, docs/search.md)

| | 항목 | 할 일 |
| --- | --- | --- |
| [ ] | 운영 서버 | Meilisearch Cloud(또는 VM) 만들기 |
| [ ] | 키 | 마스터 키·검색 전용 키를 함수 비밀값에만. 앱에는 넣지 않음 |
| [ ] | 초기 색인 | 운영 데이터가 있으면 처음 한 번 채우기 |

## 4. 앱 빌드 (Android)

| | 항목 | 지금 | 할 일 |
| --- | --- | --- | --- |
| [ ] | 저장소 선택 | 개발은 `arch.backend=emulator` | 배포 빌드는 `-Parch.backend=firebase` |
| [ ] | 카카오 키 | local 모드만 앱에 들어감 | 배포 빌드에 `kakao.restKey`가 없는지 확인(firebase 모드면 빈 값) |
| [ ] | 서명 | 없음 | 업로드 키 만들기, Play 앱 서명 사용. 키스토어는 저장소 밖에 보관 |
| [ ] | 축소 | `isMinifyEnabled = false` | R8 켜고 `proguard-rules.pro`에 Firebase·직렬화 규칙, 배포 빌드로 전 기능 점검 |
| [ ] | 버전 | `versionCode 1`, `versionName "1.0"` | 올릴 때마다 versionCode 증가 |
| [ ] | `allowBackup` | `true` | 로그인 토큰·로컬 DB가 백업되지 않게 끄거나 백업 규칙 지정 |
| [ ] | 앱 이름·아이콘 | 이름 미정, 아이콘은 drawable 하나 | 이름 정하기, 적응형 아이콘(mipmap)·스플래시 |
| [ ] | 형식 | | `./gradlew bundleRelease`로 AAB |
| [ ] | 오류 수집 | 없음 | Crashlytics(선택) |

## 5. 기능 점검 (운영 서버로)

| | 항목 |
| --- | --- |
| [ ] | 가입 → 서울 예시 기록 5개가 연결 화면에 보임 |
| [ ] | 새 기록: 종류 색 고르기, 키·값 입력 도움, 장소 검색(카카오), 날짜·통화·점수·테이블 저장 |
| [ ] | 같은 기록으로 추가, 상위·하위·링크, 기록 삭제 |
| [ ] | 글 발행·수정·삭제, 사진 올리기(Storage) |
| [ ] | 검색(Meilisearch), 팔로우, 알림, 차단, 신고 |
| [ ] | 계정 삭제 요청·복구 (`requestAccountDeletion`, `restoreAccount`) |
| [ ] | 오프라인·느린 네트워크에서 저장 실패 알림 창 |

## 6. 스토어·정책 (Google Play)

| | 항목 | 내용 |
| --- | --- | --- |
| [ ] | 개발자 계정 | Play Console 등록 |
| [ ] | 개인정보처리방침 | 웹 주소 필요. 모으는 것: 이메일, 프로필, 글·기록, 사진, 장소(카카오 검색어) |
| [ ] | 데이터 보안 양식 | 위 수집 항목, 암호화 전송, 삭제 요청 방법 |
| [ ] | 계정 삭제 | 앱 안 + **웹에서도** 삭제 요청할 수 있는 주소(Play 요구) |
| [ ] | 사용자 생성 콘텐츠 | 신고·차단 기능, 이용약관(금지 콘텐츠), 처리 방법 명시 |
| [ ] | 콘텐츠 등급 | 설문 작성 |
| [ ] | 대상 연령 | 아동 대상 아님 표시 |
| [ ] | 비공개 테스트 | 새 개인 계정은 출시 전 **테스터 12명, 14일** 비공개 테스트 필요 |
| [ ] | 스토어 등록정보 | 앱 이름, 설명, 스크린샷, 그래픽 이미지 |
| [ ] | 카카오 | 카카오 개발자 앱의 플랫폼·쿼터 확인, 지도·장소 데이터 출처 표기 |

## 7. 아직 정하지 않은 것

| 항목 | 메모 |
| --- | --- |
| 앱 이름 | 나중에 정하기로 함 |
| 프로필의 역할 | 연결 화면과 마이 프로필 나누기 |
| 남의 기록을 연결 화면에 | 어떻게 보일지 |
| 확대·축소 대안 | 핀치 외 버튼 |
