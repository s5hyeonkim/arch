# 공통 테스트 사례

앱(Kotlin `core:domain`)과 서버(`functions/`)가 같은 규칙을 지키는지 확인하는 입력·기대 결과 모음입니다.
두 쪽 테스트가 이 폴더의 같은 JSON 파일을 읽어 돌립니다.

- `validation/` 자료형별 값 검증 (예: 점수(5)에 6은 거부)
- `publish/` 발행 규칙 (예: 공개 글에 넣은 비공개 블록은 공개로 바뀜)
- `normalize/` 키워드·키 이름 정규화

각 파일은 `{"about": 설명, "cases": [...]}` 모양이다. 앱은 `core:domain`의 `SpecCasesTest`가, 서버는 함수 테스트가 같은 파일을 읽는다.
