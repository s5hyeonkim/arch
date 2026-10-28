import { initializeApp } from "firebase-admin/app";

initializeApp();

// 5단계에서 구조 설계 문서의 "Cloud Functions 범위" 표대로 채운다.
// publishPost, republishBlock, setBlockVisibility, deleteBlock, deletePost,
// updateProfile, requestAccountDeletion, 반응·팔로우 집계, 차단 처리,
// 검색 동기화, 신고 판단, 매일 정리.
