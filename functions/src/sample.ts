import { FieldValue, Timestamp, getFirestore } from "firebase-admin/firestore";
import { fail, callable } from "./common.js";
import { perDay, perMinute, rateLimit } from "./ratelimit.js";
import { allocateArchiveNos, parentIdOf, writeTemplate, type PublishField } from "./publishPost.js";

/**
 * 관심사 예시 블록(2026-11-16). 가입 뒤 연결 화면에서 고른 관심사만 `seedSamples`로 넣는다.
 * 비공개 보통 블록이라 사용자가 고치거나 지운다. 상위·하위·기록 링크·같은 기록을 보여 주고 통계가 나오게 짠다.
 *
 * 여행 묶음: 국내여행 서울 › 일정 1일차·2일차 › 맛집(빈대떡 2·토속촌·이문), 명소(경복궁 → 근처 맛집, 창덕궁). 숙박은 서울 바로 아래.
 * `@국내여행 서울` 대표 사진은 앱 assets(`samples/seoul.jpg`, 화면 SamplePhotoFix) — Storage 경로 규칙 때문에 서버 seed에는 넣지 않음(2026-11-18).
 * 위치(종로구·마포구)는 지역 기록이 아니라 장소 항목이 맡는다(장소 보기의 동네별 정리, 2026-11-18).
 * 쓴 돈은 통화 항목으로, 계획 금액(목표)은 맨 위 기록에만.
 */
export type SampleBlock = {
  id: string;
  keyword: string;
  title: string;
  fields: PublishField[];
  /** 지금보다 며칠 전에 쓴 기록인가(시간 줄을 보이려고). */
  daysAgo: number;
};

const text = (key: string, value: string): PublishField => ({ key, type: { kind: "text" }, value });
const items = (key: string, value: string[]): PublishField => ({ key, type: { kind: "items" }, value });
const num = (key: string, value: number): PublishField => ({ key, type: { kind: "number" }, value });
const score = (key: string, value: number, max = 5): PublishField => ({ key, type: { kind: "score", max }, value });
const check = (key: string, value: boolean): PublishField => ({ key, type: { kind: "check" }, value });
/** 기간(2026-11-11): `YYYY/MM/DD~YYYY/MM/DD`. */
const period = (key: string, value: string): PublishField => ({ key, type: { kind: "date" }, value });
const money = (key: string, code: string, value: number): PublishField => ({ key, type: { kind: "money", code }, value });
/**
 * 선택 칸 정의(2026-11-19, scope-fields.md): 옵션·옵션 색과 **하위기록도 사용**. 주인 기록에 둔다.
 * 색은 앱 팔레트(분홍·살구·베이지·민트·하늘·라벤더) 차례.
 */
const PALETTE = ["#F4C7C3", "#F6D9A8", "#EBDFCC", "#C6E6E1", "#CDE3EF", "#D9D2F0"];
const choiceDef = (key: string, multi: boolean, options: string[], value: string | string[] | null = null): PublishField => ({
  key,
  type: { kind: multi ? "choices" : "choice", options, scope: "subtree", colors: Object.fromEntries(options.map((o, i) => [o, PALETTE[i % PALETTE.length]])) },
  value,
});
/** 하위 기록의 선택 값(정의 없이 값만, 옵션은 가장 가까운 상위 정의). */
const pick = (key: string, multi: boolean, value: string | string[]): PublishField => ({ key, type: { kind: multi ? "choices" : "choice" }, value });
const ref = (kind: "parent" | "block", key: string, uid: string, b: { id: string; keyword: string; title: string }): PublishField => ({
  key,
  type: { kind },
  value: { label: `@${b.keyword} ${b.title}`, blockId: b.id, keyword: b.keyword, title: b.title, ownerId: uid },
});

/*
 * 통계가 잘 나오게 짜는 규칙(PathStats · 2026-11-17).
 * 하위 기록 탭: 같은 상위 아래 **같은 분류가 2개 이상**이어야 카드에 문장이 나오고,
 *   항목 이름·자료형이 같아야 합계·평균·비율·순위 막대가 붙는다. **서로 다른 타이틀 3개+**면 순위 막대가 산다.
 * 비교 탭: **형제 2곳 이상**(같은 상위·같은 분류, 다른 타이틀)이면 "평균보다…"·"N개 중 N위",
 *   **같은 기록 2회 이상**이면 "지난번 …에서 올랐어요". 숫자·통화·점수·체크만(메뉴·장소·글자는 비교 탭에 안 나옴).
 * 빈도: 리스트·장소·짧은 글은 **값이 겹쳐야** "자주 작성된/자주 간" 문장이 나온다.
 * 묶음마다 깊이 3·기록 9개. 계획 금액(예산·목표)은 맨 위만. 타이틀에 (1) 번호 금지.
 */
/**
 * 장소 보기(`PlaceMap`)용: 이름 + 좌표(x=경도, y=위도). 좌표가 있어야 별로 놓인다(2026-11-18).
 * kakaoId·address는 꾹 → 카카오맵용(확인된 장소).
 */
const place = (
  key: string,
  name: string,
  x: number,
  y: number,
  extra: { address?: string; area?: string; kakaoId?: string; category?: string } = {},
): PublishField => ({
  key,
  type: { kind: "place" },
  value: { name, x, y, ...extra },
});

/**
 * 여행: 서울 › 1일차(종로)·2일차(연남) › 맛집·명소, 숙박은 서울 바로 아래(2026-11-18). 가운데 단계는 위치가 아니라
 * **하루 일정**(날짜·메모가 있는 묶음). 위치는 장소 항목이 맡는다. id는 `sample_<uid>_<이름>`(예전 id 그대로: kyoto·mapo).
 */
function travelBlocks(uid: string): SampleBlock[] {
  const id = (name: string) => `sample_${uid}_${name}`;
  const seoul = { id: id("japan"), keyword: "국내여행", title: "서울" };
  const day1 = { id: id("kyoto"), keyword: "일정", title: "1일차" };
  const day2 = { id: id("mapo"), keyword: "일정", title: "2일차" };
  const food1 = { id: id("ramen1"), keyword: "맛집", title: "광장시장 빈대떡" };
  const food2 = { id: id("ramen2"), keyword: "맛집", title: "광장시장 빈대떡" };
  const chicken = { id: id("chicken"), keyword: "맛집", title: "토속촌 삼계탕" };
  const soup = { id: id("soup"), keyword: "맛집", title: "이문설농탕" };
  const palace = { id: id("inari"), keyword: "명소", title: "경복궁" };
  const palace2 = { id: id("palace2"), keyword: "명소", title: "창덕궁" };
  const stay = { id: id("stay"), keyword: "숙박", title: "북촌한옥스테이" };
  const yeonnam = { id: id("yeonnam"), keyword: "맛집", title: "연남동 칼국수" };
  const forest = { id: id("forest"), keyword: "명소", title: "경의선숲길" };
  const under = ref("parent", "일정", uid, day1);
  const underMapo = ref("parent", "일정", uid, day2);
  const underSeoul = ref("parent", "국내여행", uid, seoul);
  // 종로·마포 실제 좌표(대략)와 동네. 서울에서 장소 보기를 열면 종로구·마포구로 나뉜다.
  const gwangjang = place("장소", "광장시장", 126.9996, 37.5700, { area: "서울 종로구 예지동", address: "서울 종로구 창경궁로 88", kakaoId: "11111111" });
  const tosokchon = place("장소", "토속촌", 126.9724, 37.5816, { area: "서울 종로구 체부동", address: "서울 종로구 자하문로5길 5", kakaoId: "11111112" });
  const imun = place("장소", "이문설농탕", 126.9704, 37.5729, { area: "서울 종로구 견지동", address: "서울 종로구 우정국로 38", kakaoId: "11111113" });
  const gyeongbok = place("장소", "경복궁", 126.9769, 37.5796, { area: "서울 종로구 세종로", address: "서울 종로구 사직로 161", kakaoId: "11111114" });
  const changdeok = place("장소", "창덕궁", 126.9910, 37.5794, { area: "서울 종로구 와룡동", address: "서울 종로구 율곡로 99", kakaoId: "11111115" });
  const bukchon = place("장소", "북촌한옥마을", 126.9850, 37.5825, { area: "서울 종로구 계동", address: "서울 종로구 계동길 37", kakaoId: "11111116" });
  const yeonnamPlace = place("장소", "연남동", 126.9255, 37.5662, { area: "서울 마포구 연남동", address: "서울 마포구 연남로 1", kakaoId: "11111117" });
  const forestPlace = place("장소", "경의선숲길", 126.9225, 37.5565, { area: "서울 마포구 연남동", address: "서울 마포구 성미산로 88", kakaoId: "11111118" });
  // CSV(docs/samples/travel.csv)와 같은 나무·줄 순서: 위 → 가운데 → 잎 → 같은 기록 2회째.
  return [
    // 서울이 `동행`·`테마` 선택 칸의 주인(하위기록도 사용). 아래 기록은 값만 고른다.
    { ...seoul, daysAgo: 30, fields: [period("기간", "2025/04/03~2025/04/05"), choiceDef("동행", true, ["친구", "가족", "혼자"], ["친구"]), choiceDef("테마", true, ["궁궐", "시장", "산책", "정원"])] },
    { ...day1, daysAgo: 29, fields: [underSeoul, period("기간", "2025/04/03"), text("메모", "궁궐과 시장")] },
    { ...day2, daysAgo: 28, fields: [underSeoul, period("기간", "2025/04/04"), text("메모", "연남동 산책")] },
    { ...stay, daysAgo: 29, fields: [underSeoul, money("숙박비", "KRW", 240000), num("박", 2), score("점수", 4), bukchon] },
    { ...food1, daysAgo: 21, fields: [under, items("메뉴", ["녹두 빈대떡", "막걸리"]), money("가격", "KRW", 12000), score("점수", 4), check("재방문", false), pick("테마", true, ["시장"]), gwangjang] },
    { ...chicken, daysAgo: 20, fields: [under, items("메뉴", ["삼계탕"]), money("가격", "KRW", 20000), score("점수", 4), check("재방문", true), tosokchon] },
    { ...soup, daysAgo: 19, fields: [under, items("메뉴", ["설렁탕", "수육"]), money("가격", "KRW", 12000), score("점수", 3), check("재방문", true), imun] },
    { ...palace, daysAgo: 20, fields: [under, money("입장료", "KRW", 3000), score("점수", 5), ref("block", "근처 맛집", uid, food2), text("메모", "아침 일찍 가면 한산해요"), pick("테마", true, ["궁궐"]), gyeongbok] },
    { ...palace2, daysAgo: 19, fields: [under, money("입장료", "KRW", 3000), score("점수", 4), text("메모", "후원은 예약해야 해요"), pick("테마", true, ["궁궐", "정원"]), changdeok] },
    { ...yeonnam, daysAgo: 18, fields: [underMapo, items("메뉴", ["칼국수", "만두"]), money("가격", "KRW", 11000), score("점수", 4), check("재방문", true), yeonnamPlace] },
    { ...forest, daysAgo: 17, fields: [underMapo, money("입장료", "KRW", 0), score("점수", 5), text("메모", "산책하기 좋아요"), pick("테마", true, ["산책"]), forestPlace] },
    { ...food2, daysAgo: 2, fields: [under, items("메뉴", ["녹두 빈대떡", "고기 완자"]), money("가격", "KRW", 15000), score("점수", 5), check("재방문", true), pick("테마", true, ["시장"]), gwangjang] },
  ];
}

type Ref = { id: string; keyword: string; title: string };

/**
 * 묶음마다 **깊이 3 · 기록 9개**. 맨 위 › 가운데 › 잎.
 * 잎마다 **주력 분류 하나**에 타이틀 3+·같은 기록 2+·공통 숫자 항목을 몰아 통계가 바로 보이게.
 */

/** 맛집과 카페: 테마 › 성수 › 카페 3곳(대림 2회·지난번) · 맛집 3곳(칼국수 → 식후 카페). 메뉴·장소 값 겹침. */
function foodBlocks(uid: string): SampleBlock[] {
  const id = (n: string) => `sample_${uid}_food_${n}`;
  const theme: Ref = { id: id("theme"), keyword: "테마", title: "성수 주말" };
  const town: Ref = { id: id("town"), keyword: "동네", title: "성수" };
  const cafe1: Ref = { id: id("cafe1"), keyword: "카페", title: "대림창고" };
  const cafe2: Ref = { id: id("cafe2"), keyword: "카페", title: "대림창고" };
  const onion: Ref = { id: id("onion"), keyword: "카페", title: "어니언 성수" };
  const blue: Ref = { id: id("blue"), keyword: "카페", title: "블루보틀 성수" };
  const noodle: Ref = { id: id("noodle"), keyword: "맛집", title: "성수 칼국수" };
  const stew: Ref = { id: id("stew"), keyword: "맛집", title: "성수 감자탕" };
  const brunch: Ref = { id: id("brunch"), keyword: "맛집", title: "성수 브런치" };
  const under = ref("parent", "동네", uid, town);
  // 성수 일대 서로 다른 좌표 → 장소 보기에서 별로 흩어짐. 이름은 가게·이름으로(메뉴 겹침이 빈도).
  const daelim = place("장소", "대림창고", 127.0556, 37.5438, { area: "서울 성동구 성수동2가", address: "서울 성동구 성수이로 78", kakaoId: "22222221" });
  const onionPlace = place("장소", "어니언 성수", 127.0514, 37.5446, { area: "서울 성동구 성수동2가", address: "서울 성동구 아차산로9길 8", kakaoId: "22222222" });
  const bluePlace = place("장소", "블루보틀 성수", 127.0448, 37.5442, { area: "서울 성동구 성수동2가", address: "서울 성동구 왕십리로 63", kakaoId: "22222223" });
  const noodlePlace = place("장소", "성수 칼국수", 127.0568, 37.5421, { area: "서울 성동구 성수동2가", address: "서울 성동구 성수이로14길 12", kakaoId: "22222224" });
  const stewPlace = place("장소", "성수 감자탕", 127.0532, 37.5412, { area: "서울 성동구 성수동1가", address: "서울 성동구 뚝섬로 15", kakaoId: "22222225" });
  const brunchPlace = place("장소", "성수 브런치", 127.0482, 37.5454, { area: "서울 성동구 성수동1가", address: "서울 성동구 연무장15길 11", kakaoId: "22222226" });
  // 카페·맛집 모두 가격·점수·재방문 공통 → 형제 비교·순위 막대. 라테·플랫화이트 겹침 → 빈도.
  return [
    { ...theme, daysAgo: 25, fields: [text("메모", "주말마다 성수 돌기")] },
    { ...town, daysAgo: 24, fields: [ref("parent", "테마", uid, theme)] },
    { ...cafe1, daysAgo: 18, fields: [under, items("메뉴", ["플랫화이트"]), money("가격", "KRW", 6500), score("점수", 4), check("재방문", false), daelim] },
    { ...onion, daysAgo: 14, fields: [under, items("메뉴", ["팡도르", "라테"]), money("가격", "KRW", 12500), score("점수", 4), check("재방문", true), onionPlace] },
    { ...blue, daysAgo: 8, fields: [under, items("메뉴", ["라테"]), money("가격", "KRW", 6800), score("점수", 3), check("재방문", false), bluePlace] },
    { ...cafe2, daysAgo: 3, fields: [under, items("메뉴", ["플랫화이트", "스콘"]), money("가격", "KRW", 11000), score("점수", 5), check("재방문", true), daelim] },
    { ...noodle, daysAgo: 10, fields: [under, items("메뉴", ["칼국수", "만두"]), money("가격", "KRW", 13000), score("점수", 4), check("재방문", true), noodlePlace, ref("block", "식후 카페", uid, cafe2)] },
    { ...stew, daysAgo: 6, fields: [under, items("메뉴", ["감자탕", "공기밥"]), money("가격", "KRW", 28000), score("점수", 5), check("재방문", true), stewPlace] },
    { ...brunch, daysAgo: 5, fields: [under, items("메뉴", ["에그베네딕트", "라테"]), money("가격", "KRW", 18000), score("점수", 4), check("재방문", false), brunchPlace] },
  ];
}

/** 육아: 아기 › 시기 › 분유 2회(지난번) · 수면 3종(낮잠·저녁잠·밤잠 순위) · 병원 2곳(체중·키 형제). */
function babyBlocks(uid: string): SampleBlock[] {
  const id = (n: string) => `sample_${uid}_baby_${n}`;
  const baby: Ref = { id: id("baby"), keyword: "아기", title: "하린" };
  const season: Ref = { id: id("season"), keyword: "시기", title: "최근 한 달" };
  const feed = (n: number): Ref => ({ id: id(`feed${n}`), keyword: "수유", title: "분유" });
  const nap: Ref = { id: id("nap1"), keyword: "수면", title: "낮잠" };
  const dusk: Ref = { id: id("dusk"), keyword: "수면", title: "저녁잠" };
  const night: Ref = { id: id("night1"), keyword: "수면", title: "밤잠" };
  const check6: Ref = { id: id("check4"), keyword: "병원", title: "영유아 검진" };
  const clinic: Ref = { id: id("clinic"), keyword: "병원", title: "소아과 예방접종" };
  const under = ref("parent", "시기", uid, season);
  return [
    { ...baby, daysAgo: 160, fields: [period("생일", "2026/06/01")] },
    { ...season, daysAgo: 40, fields: [ref("parent", "아기", uid, baby), text("메모", "수유·수면·병원 기록")] },
    { ...feed(1), daysAgo: 2, fields: [under, num("양(ml)", 140)] },
    { ...feed(2), daysAgo: 0, fields: [under, num("양(ml)", 160)] },
    { ...nap, daysAgo: 1, fields: [under, num("시간(분)", 70)] },
    { ...dusk, daysAgo: 1, fields: [under, num("시간(분)", 40)] },
    { ...night, daysAgo: 0, fields: [under, num("시간(분)", 540)] },
    { ...check6, daysAgo: 30, fields: [under, num("체중(kg)", 6.4), num("키(cm)", 62)] },
    { ...clinic, daysAgo: 6, fields: [under, num("체중(kg)", 7.2), num("키(cm)", 66), text("메모", "다음 접종은 6개월"), ref("block", "이전 검진", uid, check6)] },
  ];
}

/** 독서: 목표 › 서가 › 작가 · 책 3권(쪽수·점수·완독 순위) · 읽기 데미안 3회(지난번 추이). */
function bookBlocks(uid: string): SampleBlock[] {
  const id = (n: string) => `sample_${uid}_book_${n}`;
  const goal: Ref = { id: id("goal"), keyword: "독서목표", title: "2026년 50권" };
  const shelf: Ref = { id: id("shelf"), keyword: "서가", title: "소설" };
  const author: Ref = { id: id("author"), keyword: "작가", title: "헤르만 헤세" };
  const book: Ref = { id: id("book"), keyword: "책", title: "데미안" };
  const book2: Ref = { id: id("book2"), keyword: "책", title: "수레바퀴 아래서" };
  const book3: Ref = { id: id("book3"), keyword: "책", title: "채식주의자" };
  const read = (n: number): Ref => ({ id: id(`read${n}`), keyword: "읽기", title: "데미안" });
  const under = ref("parent", "서가", uid, shelf);
  return [
    { ...goal, daysAgo: 40, fields: [num("목표(권)", 50)] },
    { ...shelf, daysAgo: 35, fields: [ref("parent", "독서목표", uid, goal)] },
    { ...author, daysAgo: 30, fields: [under, text("국적", "독일")] },
    { ...book2, daysAgo: 30, fields: [under, ref("block", "작가", uid, author), num("쪽수", 280), score("점수", 4), check("완독", true)] },
    { ...book3, daysAgo: 20, fields: [under, num("쪽수", 247), score("점수", 4), check("완독", true)] },
    { ...book, daysAgo: 12, fields: [under, ref("block", "작가", uid, author), num("쪽수", 248), score("점수", 5), check("완독", false)] },
    { ...read(1), daysAgo: 9, fields: [under, ref("block", "책", uid, book), num("진도(쪽)", 80)] },
    { ...read(2), daysAgo: 4, fields: [under, ref("block", "책", uid, book), num("진도(쪽)", 120)] },
    { ...read(3), daysAgo: 1, fields: [under, ref("block", "책", uid, book), num("진도(쪽)", 180)] },
  ];
}

/** 운동: 훈련 › 한강 › 달리기 3종(5km 3회·10km 2회·회복, 거리·시간·컨디션) · 대회(링크). */
function runBlocks(uid: string): SampleBlock[] {
  const id = (n: string) => `sample_${uid}_run_${n}`;
  const plan: Ref = { id: id("plan"), keyword: "훈련", title: "2026 봄 하프 준비" };
  const course: Ref = { id: id("course"), keyword: "코스", title: "한강" };
  const run = (n: number): Ref => ({ id: id(`run${n}`), keyword: "달리기", title: "한강 5km" });
  const long = (n: number): Ref => ({ id: id(`long${n}`), keyword: "달리기", title: "한강 10km" });
  const easy: Ref = { id: id("easy"), keyword: "달리기", title: "회복 조깅" };
  const race: Ref = { id: id("race"), keyword: "대회", title: "서울 하프마라톤" };
  const under = ref("parent", "코스", uid, course);
  // 5km·10km 같은 기록으로 지난번(페이스·컨디션 상승), 세 타이틀로 순위 막대.
  return [
    { ...plan, daysAgo: 21, fields: [period("기간", "2026/11/01~2027/04/19"), text("목표", "2시간 안에 완주")] },
    { ...course, daysAgo: 20, fields: [ref("parent", "훈련", uid, plan), text("메모", "한강 자전거길")] },
    { ...run(1), daysAgo: 14, fields: [under, num("거리(km)", 5), num("시간(분)", 31), score("컨디션", 3)] },
    { ...long(1), daysAgo: 10, fields: [under, num("거리(km)", 10), num("시간(분)", 64), score("컨디션", 3)] },
    { ...run(2), daysAgo: 7, fields: [under, num("거리(km)", 5), num("시간(분)", 29), score("컨디션", 4)] },
    { ...easy, daysAgo: 5, fields: [under, num("거리(km)", 3), num("시간(분)", 22), score("컨디션", 4)] },
    { ...long(2), daysAgo: 3, fields: [under, num("거리(km)", 10), num("시간(분)", 61), score("컨디션", 4)] },
    { ...run(3), daysAgo: 1, fields: [under, num("거리(km)", 5), num("시간(분)", 28), score("컨디션", 5)] },
    { ...race, daysAgo: 18, fields: [under, period("날짜", "2027/04/19"), money("참가비", "KRW", 50000), check("접수", true), ref("block", "준비 코스", uid, long(2))] },
  ];
}

/** 살림: 가계부 › 생활비 › 지출 7건(이마트 2회·금액 순위·구분 장보기 겹침). */
function homeBlocks(uid: string): SampleBlock[] {
  const id = (n: string) => `sample_${uid}_home_${n}`;
  const month: Ref = { id: id("month"), keyword: "가계부", title: "2026년 11월" };
  const bag: Ref = { id: id("bag"), keyword: "묶음", title: "생활비" };
  const mart = (n: number): Ref => ({ id: id(`mart${n}`), keyword: "지출", title: "이마트" });
  const fixed: Ref = { id: id("fixed"), keyword: "지출", title: "관리비" };
  const lesson: Ref = { id: id("lesson"), keyword: "지출", title: "피아노 학원" };
  const pharm: Ref = { id: id("pharm"), keyword: "지출", title: "동네 약국" };
  const transit: Ref = { id: id("transit"), keyword: "지출", title: "교통" };
  const coffee: Ref = { id: id("coffee"), keyword: "지출", title: "카페" };
  const under = ref("parent", "묶음", uid, bag);
  // 금액·구분·냈음 공통 → 합계·순위·체크 비율. 장보기 구분·품목(우유) 겹침 → 빈도. 이마트 2회 → 지난번.
  return [
    { ...month, daysAgo: 15, fields: [money("생활비목표", "KRW", 2500000)] },
    // 생활비가 `구분` 선택 칸의 주인(하위기록도 사용) → 통계에서 구분으로 거르기·몫 막대.
    { ...bag, daysAgo: 14, fields: [ref("parent", "가계부", uid, month), choiceDef("구분", false, ["장보기", "고정비", "교육비", "의료", "교통", "식비"])] },
    { ...mart(1), daysAgo: 12, fields: [under, money("금액", "KRW", 87400), pick("구분", false, "장보기"), items("품목", ["우유", "계란", "채소"]), check("냈음", true)] },
    { ...fixed, daysAgo: 10, fields: [under, money("금액", "KRW", 210000), pick("구분", false, "고정비"), check("냈음", true)] },
    { ...lesson, daysAgo: 9, fields: [under, money("금액", "KRW", 180000), pick("구분", false, "교육비"), check("냈음", true)] },
    { ...pharm, daysAgo: 7, fields: [under, money("금액", "KRW", 12500), pick("구분", false, "의료"), check("냈음", true)] },
    { ...transit, daysAgo: 5, fields: [under, money("금액", "KRW", 56000), pick("구분", false, "교통"), check("냈음", true)] },
    { ...coffee, daysAgo: 3, fields: [under, money("금액", "KRW", 6500), pick("구분", false, "식비"), check("냈음", true)] },
    { ...mart(2), daysAgo: 4, fields: [under, money("금액", "KRW", 64200), pick("구분", false, "장보기"), items("품목", ["우유", "고기", "과일"]), check("냈음", true)] },
  ];
}

/** 관심사별 예시(2026-11-16). 가입 뒤 연결 화면에서 고른 것만 넣는다. 고르지 않으면 넣지 않는다. */
export const SAMPLE_SETS: { key: string; label: string; blocks: (uid: string) => SampleBlock[] }[] = [
  { key: "travel", label: "여행", blocks: travelBlocks },
  { key: "food", label: "맛집과 카페", blocks: foodBlocks },
  { key: "baby", label: "육아", blocks: babyBlocks },
  { key: "book", label: "독서", blocks: bookBlocks },
  { key: "run", label: "운동", blocks: runBlocks },
  { key: "home", label: "살림", blocks: homeBlocks },
];

/** 예전 이름(여행 예시). 테스트와 예전 호출이 쓴다. */
export function sampleBlocks(uid: string): SampleBlock[] {
  return travelBlocks(uid);
}

/** 예시 블록을 적는다. 이미 있으면 장소 칸(좌표)만 맞춰 고친다(2026-11-18, 장소 보기). */
export async function seedSampleBlocks(db: FirebaseFirestore.Firestore, uid: string, keys: string[] = ["travel"], now = Date.now()): Promise<number> {
  const blocks: SampleBlock[] = [];
  const patch: SampleBlock[] = [];
  for (const set of SAMPLE_SETS.filter((x) => keys.includes(x.key))) {
    const list = set.blocks(uid);
    if ((await db.collection("blocks").doc(list[0].id).get()).exists) patch.push(...list);
    else blocks.push(...list);
  }
  const batch = db.batch();
  let touched = 0;
  // 이미 있는 묶음: 장소 칸만 예시 좌표로 맞춘다(다른 칸·회차는 그대로).
  for (const b of patch) {
    const places = b.fields.filter((f) => (f.type as { kind: string }).kind === "place");
    if (places.length === 0) continue;
    const ref = db.collection("blocks").doc(b.id);
    const snap = await ref.get();
    if (!snap.exists) continue;
    const cur = (snap.data()?.fields as PublishField[] | undefined) ?? [];
    let changed = false;
    const next = [...cur];
    for (const p of places) {
      const i = next.findIndex((f) => f.key === p.key && (f.type as { kind: string }).kind === "place");
      if (i >= 0) {
        if (JSON.stringify(next[i].value) !== JSON.stringify(p.value)) {
          next[i] = p;
          changed = true;
        }
      } else {
        next.push(p);
        changed = true;
      }
    }
    if (!changed) continue;
    batch.update(ref, { fields: next, updatedAt: FieldValue.serverTimestamp() });
    touched += 1;
  }
  if (blocks.length > 0) {
    // 같은 종류는 오래된 것부터 번호를 받는다.
    const ordered = [...blocks].sort((a, b) => b.daysAgo - a.daysAgo);
    const counts = new Map<string, number>();
    for (const b of ordered) counts.set(b.keyword, (counts.get(b.keyword) ?? 0) + 1);
    const next = new Map<string, number>();
    for (const [keyword, count] of counts) next.set(keyword, await allocateArchiveNos(db, uid, keyword, count));
    for (const b of ordered) {
      const archiveNo = next.get(b.keyword)!;
      next.set(b.keyword, archiveNo + 1);
      const at = Timestamp.fromMillis(now - b.daysAgo * 86_400_000);
      batch.set(db.collection("blocks").doc(b.id), {
        ownerId: uid,
        keyword: b.keyword,
        title: b.title,
        titleKey: b.title,
        fields: b.fields,
        parentId: parentIdOf(b.fields),
        visibility: "private",
        moderation: "normal",
        listable: false,
        originPostId: null,
        version: 1,
        archiveNo,
        ownerViewLinkCount: 0,
        foreignLinkCount: 0,
        createdAt: at,
        updatedAt: at,
      });
      // 이름 표는 같은 이름의 가장 최근 블록을 가리킨다(오래된 것부터 적으니 마지막이 남는다).
      batch.set(db.collection("blockNames").doc(`${uid}_${b.keyword}_${b.title}`), {
        blockId: b.id,
        ownerId: uid,
        keyword: b.keyword,
        title: b.title,
      });
    }
    // 양식은 종류마다 가장 최근 블록의 칸으로.
    const latest = new Map<string, SampleBlock>();
    for (const b of ordered) latest.set(b.keyword, b);
    for (const [keyword, b] of latest) await writeTemplate(db, batch, uid, keyword, b.fields);
    touched += blocks.length;
  }
  if (touched === 0) return 0;
  batch.set(db.collection("users").doc(uid).collection("private").doc("meta"), { sampledAt: FieldValue.serverTimestamp(), sampledSets: FieldValue.arrayUnion(...keys) }, { merge: true });
  await batch.commit();
  return touched;
}

/**
 * 관심사 예시 넣기(2026-11-16). 가입 뒤 연결 화면에서 "주로 무엇을 기록하나요?"로 고른 관심사 키들.
 * 모르는 키는 버리고, 이미 넣은 묶음은 다시 넣지 않는다. 돌려줌 { added, firstId }(firstId는 처음 넣은 묶음의 맨 위 기록).
 */
export const seedSamples = callable({}, async (request) => {
  if (!request.auth?.uid) throw fail("unauthenticated", "unauthenticated");
  const uid = request.auth.uid;
  await rateLimit(uid, "seedSamples", [perMinute(5), perDay(20)]);
  const raw = (request.data ?? {}) as { sets?: unknown };
  const keys = Array.isArray(raw.sets) ? [...new Set(raw.sets.filter((k): k is string => typeof k === "string" && SAMPLE_SETS.some((x) => x.key === k)))] : [];
  if (keys.length === 0) throw fail("invalid-argument", "bad_sets");
  const added = await seedSampleBlocks(getFirestore(), uid, keys);
  const first = SAMPLE_SETS.find((x) => x.key === keys[0])!.blocks(uid)[0].id;
  return { added, firstId: first };
});
