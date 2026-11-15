import { FieldValue, Timestamp } from "firebase-admin/firestore";
import { allocateArchiveNos, parentIdOf, writeTemplate, type PublishField } from "./publishPost.js";

/**
 * 가입하면 넣어 주는 여행 예시 블록(2026-11-10). 상위·하위·블록 링크·같은 기록을 한 번에 익히게 한다.
 * 비공개, 따로 표시하지 않는 보통 블록이라 사용자가 하나씩 고치거나 지운다.
 *
 * 국내여행 · 서울 (조부모, 기간은 항목에. 날짜는 타이틀에 넣지 않는다)
 *  └ 지역 · 종로 (부모, 2026-11-16 여행 · 종로 2박에서 바꿈)
 *     ├ 숙박 · 북촌한옥스테이 (숙박비, 박: 하위 기록 통계의 쓴 돈)
 *     ├ 맛집 · 광장시장 빈대떡 (같은 기록 2번: 3주 전, 이틀 전)
 *     └ 명소 · 경복궁 (블록 링크 → 최근 광장시장 빈대떡)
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
/** 기간(2026-11-11): `YYYY/MM/DD~YYYY/MM/DD`. */
const period = (key: string, value: string): PublishField => ({ key, type: { kind: "date" }, value });
const money = (key: string, code: string, value: number): PublishField => ({ key, type: { kind: "money", code }, value });
const ref = (kind: "parent" | "block", key: string, uid: string, b: { id: string; keyword: string; title: string }): PublishField => ({
  key,
  type: { kind },
  value: { label: `@${b.keyword} ${b.title}`, blockId: b.id, keyword: b.keyword, title: b.title, ownerId: uid },
});

/** 예시 블록 여섯 개. id는 `sample_<uid>_<이름>`이라 다시 불러도 같은 블록이다. */
export function sampleBlocks(uid: string): SampleBlock[] {
  const id = (name: string) => `sample_${uid}_${name}`;
  // id 이름(japan, kyoto …)은 처음 넣을 때 정한 것이라 그대로 둔다(이미 받은 계정에서 다시 넣지 않게).
  const seoul = { id: id("japan"), keyword: "국내여행", title: "서울" };
  const jongno = { id: id("kyoto"), keyword: "지역", title: "종로" };
  const food1 = { id: id("ramen1"), keyword: "맛집", title: "광장시장 빈대떡" };
  const food2 = { id: id("ramen2"), keyword: "맛집", title: "광장시장 빈대떡" };
  const palace = { id: id("inari"), keyword: "명소", title: "경복궁" };
  const stay = { id: id("stay"), keyword: "숙박", title: "북촌한옥스테이" };
  return [
    { ...seoul, daysAgo: 30, fields: [period("기간", "2025/04/03~2025/04/05"), items("동행", ["친구 2명"])] },
    {
      ...jongno,
      daysAgo: 29,
      fields: [ref("parent", "국내여행", uid, seoul)],
    },
    {
      ...stay,
      daysAgo: 29,
      fields: [ref("parent", "지역", uid, jongno), text("이름", "북촌한옥스테이"), money("숙박비", "KRW", 240000), num("박", 2)],
    },
    {
      ...food1,
      daysAgo: 21,
      fields: [ref("parent", "지역", uid, jongno), items("메뉴", ["녹두 빈대떡", "막걸리"]), money("가격", "KRW", 12000), num("점수", 4)],
    },
    {
      ...food2,
      daysAgo: 2,
      fields: [ref("parent", "지역", uid, jongno), items("메뉴", ["녹두 빈대떡", "고기 완자"]), money("가격", "KRW", 15000), num("점수", 5)],
    },
    {
      ...palace,
      daysAgo: 20,
      fields: [ref("parent", "지역", uid, jongno), money("입장료", "KRW", 3000), ref("block", "근처 맛집", uid, food2), text("메모", "아침 일찍 가면 한산해요")],
    },
  ];
}

/** 예시 블록을 적는다. 이미 있으면(다시 부름) 아무것도 하지 않는다. */
export async function seedSampleBlocks(db: FirebaseFirestore.Firestore, uid: string, now = Date.now()): Promise<number> {
  const blocks = sampleBlocks(uid);
  if ((await db.collection("blocks").doc(blocks[0].id).get()).exists) return 0;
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
  batch.set(db.collection("users").doc(uid).collection("private").doc("meta"), { sampledAt: FieldValue.serverTimestamp() }, { merge: true });
  await batch.commit();
  return blocks.length;
}
