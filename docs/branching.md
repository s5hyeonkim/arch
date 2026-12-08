# 브랜치와 커밋 규칙 (2026-12-03)

## 브랜치

| 브랜치 | 쓰임 | 예 |
| --- | --- | --- |
| `main` | 늘 빌드되고 바로 출시할 수 있는 상태. 여기서 직접 작업하지 않는다 | |
| `feature/…` | 새 기능 | `feature/notices-settings` |
| `fix/…` | 버그, 빌드 오류 | `fix/settings-crash` |
| `design/…` | 화면 다듬기, 문구, 크기 | `design/topbar-icons` |
| `docs/…` | 명세, 정책 문서만 | `docs/privacy-push` |

- 이름은 영어 소문자와 하이픈. 하루 이틀 안에 끝나는 크기로 자른다.
- `main`에서 브랜치를 만들고, Mac 빌드와 테스트(`./gradlew assembleDebug testDebugUnitTest :core:domain:test`, 서버를 고쳤으면 `functions`의 `npm test`)가 통과하면 **브랜치를 GitHub에 올리고 PR로 `main`에 합친다**(2026-12-07). 병합 방식은 `Create a merge commit`(병합 커밋을 남김, `--no-ff`와 같음). PR 제목은 브랜치의 대표 커밋 메시지, 본문에 한 줄 요약. 로컬 `main`에 직접 병합하지 않는다.
- 합친 브랜치는 GitHub의 `Delete branch`로 지운다(PR 기록은 남음). 그다음 로컬은 `git checkout main && git pull`. `main`의 첫 부모만 따라가면(`git log --first-parent`) PR 단위로 읽힌다.
- 브랜치 여럿이 앞 브랜치에 기대면(쌓인 브랜치) PR을 모두 `main` 대상으로 열고 앞에서부터 차례로 합친다. 앞 PR이 합쳐지면 뒤 PR의 변경 목록이 저절로 줄어든다.
- 빌드 보장은 병합 커밋 기준. 브랜치 안 커밋은 `[서버]` `[앱]` `[명세]`처럼 종류별로 나눠도 되고, 그 중간 커밋만으로는 빌드가 안 될 수 있다.
- 세션이 여럿이면 세션마다 자기 브랜치와 자기 폴더(`git worktree add ../arch-1.0-<이름> -b feature/…`). 한 폴더에서 브랜치만 바꾸면 커밋 안 한 파일까지 바뀌거나 섞인다. 남의 브랜치 파일은 건드리지 않는다.
- 원격은 GitHub 비공개 저장소 `s5hyeonkim/arch`(2026-12-03 연결). 올리는 건 브랜치(`git push -u origin <브랜치>`), `main`은 PR로만 바뀐다.

## 커밋 메시지

`[앱] 내용`, `[서버] 내용`, `[명세] 내용`, `[설정] 내용`. 여러 곳을 고치면 `[앱][서버]`처럼 잇는다. 내용은 한국어, 무엇이 바뀌었는지 한 줄. 필요하면 빈 줄 뒤에 설명.

| 머리말 | 파일 |
| --- | --- |
| `[앱]` | `app/`, `core/`, `feature/`, gradle 파일 |
| `[서버]` | `functions/`, `hosting/`, `rules-test/`, `firestore.rules`, `storage.rules`, `firebase.json` |
| `[명세]` | `docs/`, `*.md` |
| `[설정]` | `.gitignore` 같은 그 밖의 것 |

## 출시

Play에 올릴 때마다 `main`에 `v1.0.0`, `v1.0.1` 태그. 출시 뒤 급한 수정은 `fix/…`에서 해서 다음 번호로.

## 지난 기록

2026-10-28 ~ 12-03의 커밋 491개는 단계별 브랜치 13개로 나눠 `main`에 병합해 두었다(원래 순서와 날짜 그대로). 옛 저장소는 `Kotlines/arch`, 백업은 `Kotlines/arch-backup/arch-20261203-1357.bundle`.

`core:domain`은 안드로이드 모듈이 아니라 `testDebugUnitTest`에 들어가지 않는다. 테스트는 `:core:domain:test`로 따로 돌린다(2026-12-08, 그 전까지 이 모듈 테스트가 돌지 않았음).
