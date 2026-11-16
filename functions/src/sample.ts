import { FieldValue, Timestamp, getFirestore } from "firebase-admin/firestore";
import { fail, callable } from "./common.js";
import { perDay, perMinute, rateLimit } from "./ratelimit.js";
import { allocateArchiveNos, parentIdOf, writeTemplate, type PublishField } from "./publishPost.js";

/**
 * 가입하면 넣어 주는 여행 예시 블록(2026-11-10). 상위·하위·블록 링크·같은 기록을 한 번에 익히게 한다.
 * 비공개, 따로 표시하지 않는 보통 블록이라 사용자가 하나씩 고치거나 지운다.
 *
 * 국내여행 서울 › 지역 종로 › 맛집(광장시장 빈대떡 2번, 토속촌 삼계탕, 이문설농탕), 명소(경복궁 → 근처 맛집 링크, 창덕궁), 숙박.
 * 쓴 돈은 통화 항목(숙박비, 가격, 입장료)으로 남기고, 예산 같은 계획 금액은 넣지 않는다(통계가 모두 더하므로).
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
const ref = (kind: "parent" | "block", key: string, uid: string, b: { id: string; keyword: string; title: string }): PublishField => ({
  key,
  type: { kind },
  value: { label: `@${b.keyword} ${b.title}`, blockId: b.id, keyword: b.keyword, title: b.title, ownerId: uid },
});

/*
 * 통계가 잘 나오게 짜는 규칙(2026-11-16).
 * - 같은 상위 아래 견주고 싶은 것은 **같은 분류**로, 항목은 **같은 이름과 자료형**으로(가격, 점수, 재방문 …).
 *   그래야 하위 기록 탭에 분류 카드가 생기고, 이 기록 탭에서 형제끼리 견준다.
 * - 한 분류에 **서로 다른 타이틀이 3개 이상**이면 순위 막대가 산다(같은 기록은 막대 하나).
 * - 다시 한 것은 **같은 타이틀(같은 기록)**로 남겨 시간 줄과 "지난번" 비교가 나오게 한다.
 * - 계획 금액(예산, 목표)은 맨 위 기록에만 두고 하위의 쓴 돈과 섞지 않는다.
 */
const place = (key: string, name: string): PublishField => ({ key, type: { kind: "place" }, value: { name } });

/** 여행: 서울 › 종로 › 맛집 셋(빈대떡은 2번) · 명소 둘 · 숙박 하나. id는 `sample_<uid>_<이름>`(예전 id 그대로). */
function travelBlocks(uid: string): SampleBlock[] {
  const id = (name: string) => `sample_${uid}_${name}`;
  const seoul = { id: id("japan"), keyword: "국내여행", title: "서울" };
  const jongno = { id: id("kyoto"), keyword: "지역", title: "종로" };
  const food1 = { id: id("ramen1"), keyword: "맛집", title: "광장시장 빈대떡" };
  const food2 = { id: id("ramen2"), keyword: "맛집", title: "광장시장 빈대떡" };
  const chicken = { id: id("chicken"), keyword: "맛집", title: "토속촌 삼계탕" };
  const soup = { id: id("soup"), keyword: "맛집", title: "이문설농탕" };
  const palace = { id: id("inari"), keyword: "명소", title: "경복궁" };
  const palace2 = { id: id("palace2"), keyword: "명소", title: "창덕궁" };
  const stay = { id: id("stay"), keyword: "숙박", title: "북촌한옥스테이" };
  const under = ref("parent", "지역", uid, jongno);
  return [
    { ...seoul, daysAgo: 30, fields: [period("기간", "2025/04/03~2025/04/05"), items("동행", ["친구 2명"])] },
    { ...jongno, daysAgo: 29, fields: [ref("parent", "국내여행", uid, seoul)] },
    { ...stay, daysAgo: 29, fields: [under, money("숙박비", "KRW", 240000), num("박", 2), score("점수", 4)] },
    { ...food1, daysAgo: 21, fields: [under, items("메뉴", ["녹두 빈대떡", "막걸리"]), money("가격", "KRW", 12000), score("점수", 4), check("재방문", false), place("장소", "광장시장")] },
    { ...chicken, daysAgo: 20, fields: [under, items("메뉴", ["삼계탕"]), money("가격", "KRW", 20000), score("점수", 4), check("재방문", true), place("장소", "토속촌")] },
    { ...soup, daysAgo: 19, fields: [under, items("메뉴", ["설렁탕", "수육"]), money("가격", "KRW", 12000), score("점수", 3), check("재방문", true), place("장소", "이문설농탕")] },
    { ...food2, daysAgo: 2, fields: [under, items("메뉴", ["녹두 빈대떡", "고기 완자"]), money("가격", "KRW", 15000), score("점수", 5), check("재방문", true), place("장소", "광장시장")] },
    { ...palace, daysAgo: 20, fields: [under, money("입장료", "KRW", 3000), score("점수", 5), ref("block", "근처 맛집", uid, food2), text("메모", "아침 일찍 가면 한산해요")] },
    { ...palace2, daysAgo: 19, fields: [under, money("입장료", "KRW", 3000), score("점수", 4), text("메모", "후원은 예약해야 해요")] },
  ];
}

type Ref = { id: string; keyword: string; title: string };

/** 맛집과 카페: 성수 › 카페 셋(대림창고는 2번) · 맛집 둘(→ 식후 카페 링크). */
function foodBlocks(uid: string): SampleBlock[] {
  const id = (n: string) => `sample_${uid}_food_${n}`;
  const town: Ref = { id: id("town"), keyword: "동네", title: "성수" };
  const cafe1: Ref = { id: id("cafe1"), keyword: "카페", title: "대림창고" };
  const cafe2: Ref = { id: id("cafe2"), keyword: "카페", title: "대림창고" };
  const onion: Ref = { id: id("onion"), keyword: "카페", title: "어니언 성수" };
  const blue: Ref = { id: id("blue"), keyword: "카페", title: "블루보틀 성수" };
  const noodle: Ref = { id: id("noodle"), keyword: "맛집", title: "성수 칼국수" };
  const stew: Ref = { id: id("stew"), keyword: "맛집", title: "성수 감자탕" };
  const under = ref("parent", "동네", uid, town);
  return [
    { ...town, daysAgo: 25, fields: [text("메모", "주말마다 가는 동네")] },
    { ...cafe1, daysAgo: 18, fields: [under, items("메뉴", ["플랫화이트"]), money("가격", "KRW", 6500), score("점수", 4), check("재방문", false)] },
    { ...onion, daysAgo: 14, fields: [under, items("메뉴", ["팡도르", "라테"]), money("가격", "KRW", 12500), score("점수", 4), check("재방문", true)] },
    { ...blue, daysAgo: 8, fields: [under, items("메뉴", ["라테"]), money("가격", "KRW", 6800), score("점수", 3), check("재방문", false)] },
    { ...cafe2, daysAgo: 3, fields: [under, items("메뉴", ["플랫화이트", "스콘"]), money("가격", "KRW", 11000), score("점수", 5), check("재방문", true)] },
    { ...noodle, daysAgo: 10, fields: [under, items("메뉴", ["칼국수", "만두"]), money("가격", "KRW", 13000), score("점수", 4), ref("block", "식후 카페", uid, cafe2)] },
    { ...stew, daysAgo: 6, fields: [under, items("메뉴", ["감자탕"]), money("가격", "KRW", 28000), score("점수", 5)] },
  ];
}

/** 육아: 하린 › 수유(분유 3번) · 수면(낮잠 2번, 밤잠 2번) · 병원 둘. */
function babyBlocks(uid: string): SampleBlock[] {
  const id = (n: string) => `sample_${uid}_baby_${n}`;
  const baby: Ref = { id: id("baby"), keyword: "아기", title: "하린" };
  const feed = (n: number): Ref => ({ id: id(`feed${n}`), keyword: "수유", title: "분유" });
  const nap = (n: number): Ref => ({ id: id(`nap${n}`), keyword: "수면", title: "낮잠" });
  const night = (n: number): Ref => ({ id: id(`night${n}`), keyword: "수면", title: "밤잠" });
  const clinic: Ref = { id: id("clinic"), keyword: "병원", title: "소아과 예방접종" };
  const check6: Ref = { id: id("check4"), keyword: "병원", title: "영유아 검진" };
  const under = ref("parent", "아기", uid, baby);
  return [
    { ...baby, daysAgo: 160, fields: [period("생일", "2026/06/01")] },
    { ...feed(1), daysAgo: 2, fields: [under, num("양(ml)", 140)] },
    { ...feed(2), daysAgo: 1, fields: [under, num("양(ml)", 160)] },
    { ...feed(3), daysAgo: 0, fields: [under, num("양(ml)", 150)] },
    { ...nap(1), daysAgo: 1, fields: [under, num("시간(분)", 50)] },
    { ...nap(2), daysAgo: 0, fields: [under, num("시간(분)", 70)] },
    { ...night(1), daysAgo: 1, fields: [under, num("시간(분)", 540)] },
    { ...night(2), daysAgo: 0, fields: [under, num("시간(분)", 600)] },
    { ...check6, daysAgo: 40, fields: [under, num("체중(kg)", 6.4), num("키(cm)", 62)] },
    { ...clinic, daysAgo: 6, fields: [under, num("체중(kg)", 7.2), num("키(cm)", 66), text("메모", "다음 접종은 6개월")] },
  ];
}

/** 독서: 2026년 50권 › 책 셋(데미안 › 읽기 2번 · 문장), 책 → 작가 링크. */
function bookBlocks(uid: string): SampleBlock[] {
  const id = (n: string) => `sample_${uid}_book_${n}`;
  const goal: Ref = { id: id("goal"), keyword: "독서목표", title: "2026년 50권" };
  const author: Ref = { id: id("author"), keyword: "작가", title: "헤르만 헤세" };
  const book: Ref = { id: id("book"), keyword: "책", title: "데미안" };
  const book2: Ref = { id: id("book2"), keyword: "책", title: "수레바퀴 아래서" };
  const book3: Ref = { id: id("book3"), keyword: "책", title: "채식주의자" };
  const read = (n: number): Ref => ({ id: id(`read${n}`), keyword: "읽기", title: "데미안" });
  const line: Ref = { id: id("line"), keyword: "문장", title: "새는 알에서 나오려고 투쟁한다" };
  const inGoal = ref("parent", "독서목표", uid, goal);
  return [
    { ...goal, daysAgo: 40, fields: [num("목표(권)", 50)] },
    { ...author, daysAgo: 30, fields: [text("국적", "독일")] },
    { ...book2, daysAgo: 30, fields: [inGoal, ref("block", "작가", uid, author), num("쪽수", 280), score("점수", 4), check("다 읽음", true)] },
    { ...book3, daysAgo: 20, fields: [inGoal, num("쪽수", 247), score("점수", 4), check("다 읽음", true)] },
    { ...book, daysAgo: 12, fields: [inGoal, ref("block", "작가", uid, author), num("쪽수", 248), score("점수", 5), check("다 읽음", false)] },
    { ...read(1), daysAgo: 9, fields: [ref("parent", "책", uid, book), num("읽은 쪽", 80)] },
    { ...read(2), daysAgo: 4, fields: [ref("parent", "책", uid, book), num("읽은 쪽", 120)] },
    { ...line, daysAgo: 4, fields: [ref("parent", "책", uid, book), num("쪽", 123), text("메모", "다시 읽고 싶은 문장")] },
  ];
}

/** 운동: 봄 하프 준비 › 달리기(5km 3번, 10km 2번) · 대회. */
function runBlocks(uid: string): SampleBlock[] {
  const id = (n: string) => `sample_${uid}_run_${n}`;
  const plan: Ref = { id: id("plan"), keyword: "훈련", title: "2026 봄 하프 준비" };
  const run = (n: number): Ref => ({ id: id(`run${n}`), keyword: "달리기", title: "한강 5km" });
  const long = (n: number): Ref => ({ id: id(`long${n}`), keyword: "달리기", title: "한강 10km" });
  const race: Ref = { id: id("race"), keyword: "대회", title: "서울 하프마라톤" };
  const under = ref("parent", "훈련", uid, plan);
  return [
    { ...plan, daysAgo: 21, fields: [period("기간", "2026/11/01~2027/04/19"), text("목표", "2시간 안에 완주")] },
    { ...run(1), daysAgo: 14, fields: [under, num("거리(km)", 5), num("시간(분)", 31), score("컨디션", 3)] },
    { ...long(1), daysAgo: 10, fields: [under, num("거리(km)", 10), num("시간(분)", 64), score("컨디션", 3)] },
    { ...run(2), daysAgo: 7, fields: [under, num("거리(km)", 5), num("시간(분)", 29), score("컨디션", 4)] },
    { ...long(2), daysAgo: 3, fields: [under, num("거리(km)", 10), num("시간(분)", 61), score("컨디션", 4)] },
    { ...run(3), daysAgo: 1, fields: [under, num("거리(km)", 5), num("시간(분)", 28), score("컨디션", 5)] },
    { ...race, daysAgo: 20, fields: [under, period("날짜", "2027/04/19"), money("참가비", "KRW", 50000), check("접수", true)] },
  ];
}

/** 살림: 2026년 11월 › 지출 넷(이마트는 2번), 구분으로 장보기·고정비·교육비·의료를 나눈다. */
function homeBlocks(uid: string): SampleBlock[] {
  const id = (n: string) => `sample_${uid}_home_${n}`;
  const month: Ref = { id: id("month"), keyword: "가계부", title: "2026년 11월" };
  const mart = (n: number): Ref => ({ id: id(`mart${n}`), keyword: "지출", title: "이마트" });
  const fixed: Ref = { id: id("fixed"), keyword: "지출", title: "관리비" };
  const lesson: Ref = { id: id("lesson"), keyword: "지출", title: "피아노 학원" };
  const pharm: Ref = { id: id("pharm"), keyword: "지출", title: "동네 약국" };
  const under = ref("parent", "가계부", uid, month);
  return [
    { ...month, daysAgo: 15, fields: [money("생활비 목표", "KRW", 2500000)] },
    { ...mart(1), daysAgo: 12, fields: [under, money("금액", "KRW", 87400), text("구분", "장보기"), items("품목", ["우유", "계란", "채소"])] },
    { ...fixed, daysAgo: 10, fields: [under, money("금액", "KRW", 210000), text("구분", "고정비")] },
    { ...lesson, daysAgo: 9, fields: [under, money("금액", "KRW", 180000), text("구분", "교육비"), check("냈음", true)] },
    { ...pharm, daysAgo: 7, fields: [under, money("금액", "KRW", 12500), text("구분", "의료")] },
    { ...mart(2), daysAgo: 4, fields: [under, money("금액", "KRW", 64200), text("구분", "장보기"), items("품목", ["고기", "과일"])] },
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

/** 예시 블록을 적는다. 이미 있으면(다시 부름) 아무것도 하지 않는다. */
export async function seedSampleBlocks(db: FirebaseFirestore.Firestore, uid: string, keys: string[] = ["travel"], now = Date.now()): Promise<number> {
  // 이미 넣은 묶음(맨 앞 기록이 있으면)은 건너뛴다.
  const blocks: SampleBlock[] = [];
  for (const set of SAMPLE_SETS.filter((x) => keys.includes(x.key))) {
    const list = set.blocks(uid);
    if (!(await db.collection("blocks").doc(list[0].id).get()).exists) blocks.push(...list);
  }
  if (blocks.length === 0) return 0;
  const batch = db.batch();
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
  batch.set(db.collection("users").doc(uid).collection("private").doc("meta"), { sampledAt: FieldValue.serverTimestamp(), sampledSets: FieldValue.arrayUnion(...keys) }, { merge: true });
  await batch.commit();
  return blocks.length;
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
