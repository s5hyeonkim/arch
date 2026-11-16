# 설계 문서

기능의 기준은 저장소 루트의 [`feature-spec.md`](../feature-spec.md)(목차)와 [`spec/`](spec/) 문서들입니다. 개념 정의는 [spec/concepts.md](spec/concepts.md), 결정 이력은 [decisions.md](decisions.md)입니다. 이 폴더는 그 명세를 어떻게 만들지 적은 설계입니다. 명세와 설계가 어긋나면 명세를 따르고, 설계를 고칩니다.

| 문서 | 내용 |
| --- | --- |
| [architecture.md](architecture.md) | 목표 도메인 모델, Firestore 구조 요약, 검색 엔진, Cloud Functions 범위, 모듈과 계층, 개발 단계 |
| [db.md](db.md) | 컬렉션 스키마, 쿼리와 복합 인덱스, 쓰기 흐름, 검색 인덱스, Room, 수명과 한계 |
| [screens.md](screens.md) | 화면 흐름, 화면 목록, 화면 구조 규칙, 프론트 검토 결과 |
| [api.md](api.md) | 앱과 Cloud Functions 사이의 약속: 공통 규칙, 오류, 함수 목록, `createProfile`, `publishPost` |
| [search.md](search.md) | 검색 엔진 결정과 시험, 색인 설정, 사용자 범위 토큰, 동기화, 질의, 작업 순서 |
| [composer.md](composer.md) | 작성 화면의 상태와 `reduce`, 동작과 효과, 발행 요청과 응답, 화면 부품 |
| [design-system.md](design-system.md) | 색·모양·그림자·간격 기준(Powdered Minimalist Archive). 글꼴은 Noto Serif KR · Noto Sans KR |

2026-10-29부터 이 파일들이 원본입니다. 예전 claude.ai 문서 "arch 구조 설계"는 더 고치지 않습니다.
