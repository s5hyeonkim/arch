# arch

매거진처럼 보이는 글을 발행하는 큐레이터 SNS. 기능은 `feature-spec.md`를 따른다.

## 저장소 선택

`arch.backend`로 앱이 쓰는 저장소를 고른다. 저장소 맨 위 `local.properties`(git에 안 올라감, 기기마다)에 `arch.backend=emulator`처럼 적는다. 실행할 때 `-Parch.backend=...`를 주면 그게 먼저다. 읽는 순서: `-P` > `local.properties` > `~/.gradle/gradle.properties` > `memory`. 저장소의 `gradle.properties`에는 두지 않는다(12-07).

| 값 | 쓰는 곳 | 필요한 것 |
| --- | --- | --- |
| `memory` (기본) | 앱 안의 예시 데이터. 앱을 끄면 사라진다 | 없음 |
| `local` | 기기 안 Room(`arch-local.db`의 `local_social`, 연결 화면 기록은 `local_graph`, 2026-11-10). 서버 없이 쓰고, 껐다 켜도 남는다. 글 사진은 `files/photos/`, 기록 사진은 `files/blocks/`에 복사. 로그인은 기기 안 계정(이메일·비밀번호를 기기에만 저장, 인증 메일 없음) | 없음 |
| `firebase` | 실제 Firebase 프로젝트 | `app/google-services.json` (없으면 빌드가 멈춤) |
| `emulator` | 로컬 Firebase 에뮬레이터 (`demo-arch`) | `firebase emulators:start` 실행 중 |

## Firebase 프로젝트 연결

1. [Firebase 콘솔](https://console.firebase.google.com)에서 프로젝트를 만든다.
2. **Firestore Database → 데이터베이스 만들기**: Standard 버전, 위치 `asia-northeast3 (Seoul)`, **프로덕션 모드**로 시작한다. 위치는 나중에 바꿀 수 없다.
3. **프로젝트 설정 → 앱 추가 → Android**: 패키지 이름 `com.arch.sns`. 받은 `google-services.json`을 `app/`에 둔다. 이 파일은 `.gitignore`에 들어 있어 커밋되지 않는다. 다른 컴퓨터에서는 콘솔에서 다시 받는다.
4. 규칙과 인덱스를 배포한다 (Firebase CLI, 이 폴더에서):

   ```sh
   npm install -g firebase-tools
   firebase login
   firebase use --add          # 만든 프로젝트를 고르고 별칭은 prod
   firebase deploy --only firestore:rules,firestore:indexes --project prod
   ```

5. 앱을 `-Parch.backend=firebase`로 실행하면 실제 프로젝트에 붙는다. 데이터 계층(5단계)이 들어오기 전까지는 연결 확인용이다.

Cloud Functions와 Cloud Storage(사진)는 Blaze 요금제가 필요하다. Firestore만 쓰는 지금은 무료 요금제로 충분하다.

## 로컬 에뮬레이터

```sh
cd functions && npm install && npm run build && cd ..
firebase emulators:start --project demo-arch --import=.emulator-data --export-on-exit
```

`--import`/`--export-on-exit`이 없으면 에뮬레이터를 끌 때 계정·글·블록이 모두 지워진다. 그 상태로 앱이 예전 로그인을 들고 있으면 발행할 때 "2 underlying tasks failed"(로그인 토큰을 못 얻음)가 난다. 그때는 앱에서 로그아웃한 뒤 다시 가입·로그인하거나 앱 데이터를 지운다.

앱은 `-Parch.backend=emulator`로 실행한다. 안드로이드 에뮬레이터에서 호스트 컴퓨터는 `10.0.2.2`다.

## 보안 규칙 테스트

`firestore.rules`를 바꾸면 배포 전에 테스트를 돌린다. 에뮬레이터는 Java가 필요하다(버전 오류가 나면 Android Studio에 들어 있는 JDK를 쓴다).

```sh
cd rules-test
npm install
# Java 버전 오류가 날 때만: export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
npm run emulate
cd ..
firebase deploy --only firestore:rules --project prod   # 테스트가 모두 통과한 뒤
```

## 카카오 장소 검색 키 (장소 자료형)

키는 저장소에 올리지 않는다.

| 실행 | 넣는 곳 |
| --- | --- |
| 실제 Firebase | `firebase functions:secrets:set KAKAO_REST_KEY` (함수 `searchPlace`가 씀) |
| 에뮬레이터 | `functions/.secret.local`에 `KAKAO_REST_KEY=키` 한 줄 (git에 안 올라감) |
| local 모드 | `local.properties`에 `kakao.restKey=키` (앱이 직접 부름. 개발용, 배포 금지) |
| memory 모드 | 없음. 장소는 이름만 적혀 "확인 안 됨"으로 남는다 |
