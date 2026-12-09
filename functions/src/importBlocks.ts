import { getFirestore, FieldValue, Timestamp } from "firebase-admin/firestore";
import { callable, fail } from "./common.js";
import { perDay, perMinute, rateLimit } from "./ratelimit.js";
import { allocateArchiveNos, dateValue, keywordProblem, storedFields, writeTemplate, type PublishField } from "./publishPost.js";
import { BODY_MAX, RECORDED_SPAN_MAX_MS, SUBTITLE_MAX } from "./blockOps.js";

/**
 * CSV 가져오기(명세 "CSV 가져오기·내보내기", 2026-11-13 계층 열).
 * 앱이 CSV를 읽어 계층 열(`@종류`)과 항목 열로 나눠 보낸다. 서버는 줄마다 경로를 위에서부터 찾거나 만들고
 * (이미 있는 내 기록은 다시 쓴다), 마지막 단계에 항목을 넣은 새 기록을 만든다(같은 이름이면 같은 기록으로 추가).
 */

export const IMPORT_MAX_ROWS = 200;
export const IMPORT_MAX_LEVELS = 8;
export const IMPORT_MAX_FIELDS = 30;
const MAX_TITLE = 40;
const MAX_TEXT = 1000;
const MAX_ITEMS = 30;

/** 가져오기에서 받는 자료형. 상위·기록·장소·표는 CSV로 만들지 않는다. 단일·다중 선택은 옵션을 열 값에서 모은다. */
const IMPORT_KINDS = new Set(["text", "url", "items", "percent", "number", "score", "money", "date", "check", "choice", "choices"]);

export type ImportField = { key: string; type: { kind: string; max?: number; code?: string; options?: string[] } };
/** 경로 칸 하나. 계층 열 종류를 그 칸만 바꿀 수 있다(CSV 칸 `@종류 타이틀`, 내보내기에서 단계 종류가 섞일 때). */
export type ImportStep = { keyword: string; title: string };
/** [subtitle]·[body]는 CSV `요약`·`본문` 열(12-08). 맨 아래 기록에만. */
export type ImportRow = { path: ImportStep[]; values: unknown[]; at?: number; end?: number; subtitle?: string; body?: string };
export type ImportInput = { levels: string[]; fields: ImportField[]; rows: ImportRow[] };

/** 이미 있는 내 기록(계층에 쓰는 종류만). [at]은 언제(recordedAt)·없으면 만든 시각. */
export type ExistingBlock = { id: string; keyword: string; title: string; parentId: string | null; at: number };

/** 만들 기록 하나. parent는 이미 있는 블록 id이거나, 이번에 만들 기록의 ref(`new:n`). */
export type PlannedBlock = {
  ref: string;
  keyword: string;
  title: string;
  parent: string | null;
  fields: PublishField[];
  at?: number;
  row: number;
  leaf: boolean;
  subtitle?: string;
  body?: string;
  /** 기간 끝(12-09, `날짜` 열이 기간). */
  end?: number;
};

export type ImportPlan = {
  blocks: PlannedBlock[];
  reused: number;
  merged: number;
  skipped: { row: number; reason: string; key?: string }[];
};

/** 같은 기록 판정용 타이틀(연결 화면과 같이: 띄어쓰기 빼고 소문자, NFC). */
export function sameTitle(title: string): string {
  return title.normalize("NFC").replace(/\s+/g, "").toLowerCase();
}

/** 요청 모양 검사. 틀리면 invalid-argument. 줄 하나의 값 문제는 계획에서 건너뛴다. */
export function readImport(data: unknown): ImportInput {
  const d = (data ?? {}) as Record<string, unknown>;
  const bad = (problem: string, key?: string) =>
    fail("invalid-argument", "invalid_import", { items: [key === undefined ? { problem } : { problem, key }] });
  if (!Array.isArray(d.levels) || d.levels.length < 1 || d.levels.length > IMPORT_MAX_LEVELS) throw bad("levels_shape");
  const levels = d.levels.map((k) => (typeof k === "string" ? k.trim() : ""));
  for (const k of levels) {
    const p = keywordProblem(k);
    if (p) throw bad(p, k);
  }
  if (!Array.isArray(d.fields) || d.fields.length > IMPORT_MAX_FIELDS) throw bad("fields_shape");
  const fields: ImportField[] = [];
  for (const raw of d.fields as Record<string, unknown>[]) {
    const key = typeof raw?.key === "string" ? raw.key.trim() : "";
    const type = (raw?.type ?? {}) as { kind?: unknown; max?: unknown; code?: unknown; options?: unknown };
    if (!key || [...key].length > 20 || /[\s#@,:]/.test(key) || /^\d+$/.test(key)) throw bad("key_bad", key);
    if (typeof type.kind !== "string" || !IMPORT_KINDS.has(type.kind)) throw bad("kind_bad", key);
    if (levels.includes(key)) throw bad("key_is_level", key);
    if (fields.some((f) => f.key === key)) throw bad("key_duplicate", key);
    const t: ImportField["type"] = { kind: type.kind };
    if (type.kind === "score") t.max = [5, 6, 10, 100].includes(Number(type.max)) ? Number(type.max) : 5;
    if (type.kind === "money") t.code = typeof type.code === "string" && /^[A-Z]{3}$/.test(type.code) ? type.code : "KRW";
    if (type.kind === "choice" || type.kind === "choices") {
      if (Array.isArray(type.options)) {
        const opts = [...new Set(type.options.filter((o): o is string => typeof o === "string").map((o) => [...o.trim()].slice(0, 20).join("")).filter((o) => o))].slice(0, 30);
        if (opts.length) t.options = opts;
      }
    }
    fields.push({ key, type: t });
  }
  if (!Array.isArray(d.rows) || d.rows.length < 1 || d.rows.length > IMPORT_MAX_ROWS) throw bad("rows_shape");
  const rows: ImportRow[] = (d.rows as Record<string, unknown>[]).map((r) => {
    const path: ImportStep[] = Array.isArray(r?.path)
      ? r.path.map((c, i) => {
        if (c && typeof c === "object") {
          const o = c as { keyword?: unknown; title?: unknown };
          const keyword = typeof o.keyword === "string" ? o.keyword.trim() : "";
          const p = keywordProblem(keyword);
          if (p) throw bad(p, keyword);
          return { keyword, title: typeof o.title === "string" ? o.title.trim() : "" };
        }
        return { keyword: levels[i] ?? "", title: typeof c === "string" ? c.trim() : "" };
      })
      : [];
    const values = Array.isArray(r?.values) ? r.values : [];
    if (path.length !== levels.length || values.length > fields.length) throw bad("row_shape");
    const at = typeof r?.at === "number" ? r.at : undefined;
    const end = typeof r?.end === "number" ? r.end : undefined;
    const subtitle = typeof r?.subtitle === "string" ? r.subtitle : undefined;
    const body = typeof r?.body === "string" ? r.body : undefined;
    return { path, values, at, end, subtitle, body };
  });
  return { levels, fields, rows };
}

/** 칸 값 하나를 저장 모양으로. 비었으면 undefined(그 줄에서 뺌), 틀리면 null. */
export function importValue(kind: string, value: unknown): unknown {
  if (value == null || value === "") return undefined;
  switch (kind) {
    case "text":
    case "url":
      return typeof value === "string" ? (value.trim() ? value.trim().slice(0, MAX_TEXT) : undefined) : null;
    case "items": {
      if (!Array.isArray(value)) return null;
      const items = value.filter((v): v is string => typeof v === "string").map((v) => v.trim()).filter((v) => v);
      return items.length === 0 ? undefined : items.slice(0, MAX_ITEMS);
    }
    case "choices": {
      if (!Array.isArray(value)) return null;
      const items = [...new Set(value.filter((v): v is string => typeof v === "string").map((v) => [...v.trim()].slice(0, 20).join("")).filter((v) => v))];
      return items.length === 0 ? undefined : items.slice(0, MAX_ITEMS);
    }
    case "choice":
      return typeof value === "string"
        ? (value.trim() ? [...value.trim()].slice(0, 20).join("") : undefined)
        : null;
    case "number":
    case "percent":
    case "score":
    case "money":
      return typeof value === "number" && Number.isFinite(value) ? value : null;
    case "check":
      return typeof value === "boolean" ? value : null;
    case "date":
      return dateValue(value) ?? null;
    default:
      return null;
  }
}

function atOk(at: number | undefined, now: number): boolean {
  // 언제 상한: 지금 + 1년(2026-11-16).
  return at === undefined || (Number.isFinite(at) && at >= Date.UTC(2000, 0, 1) && at <= now + 365 * 86_400_000);
}

/** UTC 날짜 키(그날 0시 밀리초). 줄 `날짜`와 회차 언제를 같은 날로 맞출 때. */
export function dayKey(ms: number): number {
  const d = new Date(ms);
  return Date.UTC(d.getUTCFullYear(), d.getUTCMonth(), d.getUTCDate());
}

/**
 * 같은 자리 회차 중 상위로 쓸 것(2026-11-20).
 * - 줄에 언제([at])가 있으면: 같은 날 회차 → 없으면 그 시각 이하로 가장 최근 → 없으면 전체 중 최근
 * - 없으면: 언제가 가장 최근인 회차
 */
export function pickExisting(cands: ExistingBlock[], at?: number): ExistingBlock | undefined {
  if (cands.length === 0) return undefined;
  const latest = (list: ExistingBlock[]) => list.reduce((a, b) => (b.at >= a.at ? b : a));
  if (at == null) return latest(cands);
  const day = dayKey(at);
  const same = cands.filter((b) => dayKey(b.at) === day);
  if (same.length) return latest(same);
  const before = cands.filter((b) => b.at <= at);
  if (before.length) return latest(before);
  return latest(cands);
}

/**
 * 줄들을 만들 기록 목록으로 바꾼다(순수 함수).
 * 모델: 이미 있는 트리에 **경로로 조회·배치**. 위 단계는 자리(찾거나 없으면 만들고), 마지막만 새 잎+항목.
 * - 위 단계: 같은 상위 아래 같은 종류·타이틀이 이번 계획이나 이미 있는 기록에 있으면 다시 쓴다.
 *   회차가 여럿이면 [pickExisting](줄 언제 · 최근 언제). 하위 유무는 보지 않는다(2026-11-20).
 * - 마지막 단계: 항상 새 기록. 같은 이름이 있으면 같은 기록으로 추가(merged). 항목 열은 여기에만.
 * - 계층 칸이 비면 그 단계를 건너뛰고 바로 위에 붙인다.
 */
export function planImport(input: ImportInput, existing: ExistingBlock[], now = Date.now()): ImportPlan {
  const blocks: PlannedBlock[] = [];
  const skipped: ImportPlan["skipped"] = [];
  let reused = 0;
  let merged = 0;
  const nodeKey = (parent: string | null, keyword: string, title: string) => `${parent ?? ""}|${keyword}|${sameTitle(title)}`;

  const existingByKey = new Map<string, ExistingBlock[]>();
  for (const b of existing) {
    const k = nodeKey(b.parentId, b.keyword, b.title);
    const list = existingByKey.get(k);
    if (list) list.push(b);
    else existingByKey.set(k, [b]);
  }
  const plannedNodes = new Map<string, string>(); // 이번에 만든 위 단계 기록
  const plannedLeaves = new Map<string, string>(); // 이번에 만든 마지막 단계 이름 → 가장 먼저 만든 기록
  const reusedIds = new Set<string>();

  input.rows.forEach((row, index) => {
    const n = index + 1;
    const steps = row.path.filter((s) => s.title);
    if (steps.length === 0) return skipped.push({ row: n, reason: "path_empty" });
    const long = steps.find((s) => [...s.title].length > MAX_TITLE);
    if (long) return skipped.push({ row: n, reason: "title_long", key: long.keyword });
    if (!atOk(row.at, now)) return skipped.push({ row: n, reason: "time_bad" });
    // 기간 끝(12-09): 시작이 있고, 시작 뒤 1년 안. 기록 언제 바꾸기와 같은 한도.
    if (row.end !== undefined && (row.at === undefined || !Number.isFinite(row.end) || row.end < row.at)) return skipped.push({ row: n, reason: "time_bad" });
    if (row.end !== undefined && row.at !== undefined && row.end - row.at > RECORDED_SPAN_MAX_MS) return skipped.push({ row: n, reason: "period_long" });
    // 요약·본문(12-08): 기록 편집과 같은 규칙(요약 한 줄 40자, 본문 줄바꿈 그대로 5000자).
    const subtitle = row.subtitle?.replace(/\n/g, " ").trim() || undefined;
    const body = row.body?.replace(/\r\n?/g, "\n").replace(/\n{3,}/g, "\n\n").trim() || undefined;
    if (subtitle && [...subtitle].length > SUBTITLE_MAX) return skipped.push({ row: n, reason: "subtitle_long" });
    if (body && [...body].length > BODY_MAX) return skipped.push({ row: n, reason: "body_long" });
    // 상위 칸 키(상위 종류)가 항목 이름과 같으면 한 기록에 같은 키가 둘
    const upKey = steps.length > 1 ? steps[steps.length - 2].keyword : null;
    if (upKey && input.fields.some((f) => f.key === upKey)) return skipped.push({ row: n, reason: "key_is_level", key: upKey });

    const values: PublishField[] = [];
    for (let i = 0; i < input.fields.length; i++) {
      const f = input.fields[i];
      const v = importValue(f.type.kind, row.values[i]);
      if (v === null) return skipped.push({ row: n, reason: "value_bad", key: f.key });
      if (v !== undefined) values.push({ key: f.key, type: f.type as PublishField["type"], value: v });
    }

    const parentField = (parent: { keyword: string; title: string; ref: string } | null): PublishField[] =>
      parent
        ? [{ key: parent.keyword, type: { kind: "parent" }, value: { label: `@${parent.keyword} ${parent.title}`, blockId: parent.ref, keyword: parent.keyword, title: parent.title } }]
        : [];

    let parent: { keyword: string; title: string; ref: string } | null = null;
    for (let i = 0; i < steps.length - 1; i++) {
      const s = steps[i];
      const k = nodeKey(parent?.ref ?? null, s.keyword, s.title);
      const planned = plannedNodes.get(k) ?? plannedLeaves.get(k);
      const found = planned ? null : pickExisting(existingByKey.get(k) ?? [], row.at);
      let ref: string;
      if (planned) ref = planned;
      else if (found) {
        ref = found.id;
        if (!reusedIds.has(ref)) { reusedIds.add(ref); reused++; }
      } else {
        ref = `new:${blocks.length}`;
        blocks.push({ ref, keyword: s.keyword, title: s.title, parent: parent?.ref ?? null, fields: parentField(parent), row: n, leaf: false });
      }
      plannedNodes.set(k, ref);
      parent = { keyword: s.keyword, title: found ? found.title : s.title, ref };
    }

    const leaf = steps[steps.length - 1];
    const lk = nodeKey(parent?.ref ?? null, leaf.keyword, leaf.title);
    if (plannedLeaves.has(lk) || plannedNodes.has(lk) || (existingByKey.get(lk)?.length ?? 0) > 0) merged++;
    const leafRef = `new:${blocks.length}`;
    if (!plannedLeaves.has(lk)) plannedLeaves.set(lk, leafRef);
    blocks.push({
      ref: leafRef,
      keyword: leaf.keyword,
      title: leaf.title,
      parent: parent?.ref ?? null,
      fields: [...parentField(parent), ...values],
      at: row.at,
      row: n,
      leaf: true,
      subtitle,
      body,
      end: row.end !== undefined && row.at !== undefined && row.end > row.at ? Math.floor(row.end) : undefined,
    });
  });
  return { blocks, reused, merged, skipped };
}

/**
 * 가져오기 호출. 한 번 200줄, 하루 1,000줄, 1분 6번(1,000줄을 200줄씩 다섯 번에 나눠 보낼 수 있게).
 * 돌려줌 `{ created, reused, merged, skipped: [{ row, reason, key? }], rootIds }`.
 */
export const importBlocks = callable({ timeoutSeconds: 120 }, async (request) => {
  if (!request.auth?.uid) throw fail("unauthenticated", "unauthenticated");
  const uid = request.auth.uid;
  const input = readImport(request.data);
  await rateLimit(uid, "importBlocks", [perMinute(6), perDay(30)]);
  await rateLimit(uid, "importRows", [perDay(1000)], Date.now(), input.rows.length);

  const db = getFirestore();
  const levelKeywords = [...new Set([...input.levels, ...input.rows.flatMap((r) => r.path.map((p) => p.keyword))])].slice(0, 30);
  const snap = await db.collection("blocks").where("ownerId", "==", uid).where("keyword", "in", levelKeywords)
    .select("keyword", "title", "parentId", "recordedAt", "createdAt").get();
  const existing: ExistingBlock[] = snap.docs.map((d) => {
    const recorded = d.get("recordedAt") as { toMillis?: () => number } | null | undefined;
    const created = d.get("createdAt") as { toMillis?: () => number } | null | undefined;
    const at = recorded?.toMillis?.() ?? created?.toMillis?.() ?? 0;
    return {
      id: d.id,
      keyword: d.get("keyword") as string,
      title: d.get("title") as string,
      parentId: (d.get("parentId") as string | null) ?? null,
      at,
    };
  });

  const now = Date.now();
  const plan = planImport(input, existing, now);
  if (plan.blocks.length === 0) return { created: 0, reused: plan.reused, merged: plan.merged, skipped: plan.skipped, rootIds: [] };

  // 실제 id와 아카이브 번호
  const ids = new Map<string, string>();
  for (const b of plan.blocks) ids.set(b.ref, db.collection("blocks").doc().id);
  const realId = (ref: string | null) => (ref == null ? null : ids.get(ref) ?? ref);
  const nextNo = new Map<string, number>();
  for (const kw of new Set(plan.blocks.map((b) => b.keyword))) {
    const count = plan.blocks.filter((b) => b.keyword === kw).length;
    nextNo.set(kw, await allocateArchiveNos(db, uid, kw, count));
  }

  const writes: ((batch: FirebaseFirestore.WriteBatch) => void)[] = [];
  plan.blocks.forEach((b, i) => {
    const id = ids.get(b.ref)!;
    const fields = storedFields(b.fields.map((f) =>
      (f.type as { kind: string }).kind === "parent"
        ? { ...f, value: { ...(f.value as Record<string, unknown>), blockId: realId((f.value as { blockId: string }).blockId), ownerId: uid } }
        : f,
    ));
    const archiveNo = nextNo.get(b.keyword)!;
    nextNo.set(b.keyword, archiveNo + 1);
    const created = Timestamp.fromMillis(now + i); // 파일 순서 = 시간 순서
    const doc: Record<string, unknown> = {
      ownerId: uid,
      keyword: b.keyword,
      title: b.title,
      titleKey: b.title,
      fields,
      parentId: realId(b.parent),
      photos: [],
      visibility: "public",
      moderation: "normal",
      listable: false,
      originPostId: null,
      version: 1,
      archiveNo,
      ownerViewLinkCount: 0,
      foreignLinkCount: 0,
      importedAt: FieldValue.serverTimestamp(),
      createdAt: created,
      updatedAt: FieldValue.serverTimestamp(),
    };
    if (b.at !== undefined) doc.recordedAt = Timestamp.fromMillis(Math.floor(b.at));
    if (b.end !== undefined) doc.recordedEnd = Timestamp.fromMillis(b.end);
    if (b.subtitle) doc.subtitle = b.subtitle;
    if (b.body) doc.body = b.body;
    writes.push((batch) => batch.set(db.collection("blocks").doc(id), doc));
    // 이름 표는 그 이름의 가장 최근 블록(같은 기록으로 추가 규칙)
    writes.push((batch) => batch.set(db.collection("blockNames").doc(`${uid}_${b.keyword}_${b.title}`), { blockId: id, ownerId: uid, keyword: b.keyword, title: b.title }));
  });
  for (let i = 0; i < writes.length; i += 400) {
    const batch = db.batch();
    writes.slice(i, i + 400).forEach((w) => w(batch));
    await batch.commit();
  }

  // 양식: 마지막 단계 종류마다 첫 기록의 칸 모양(값 없이) + 상위 칸
  const templateBatch = db.batch();
  const done = new Set<string>();
  for (const b of plan.blocks.filter((x) => x.leaf)) {
    if (done.has(b.keyword)) continue;
    done.add(b.keyword);
    const parentKey = b.fields.find((f) => (f.type as { kind: string }).kind === "parent");
    const shape: PublishField[] = [
      ...(parentKey ? [{ key: parentKey.key, type: { kind: "parent" } as PublishField["type"], value: null }] : []),
      ...input.fields.map((f) => ({ key: f.key, type: f.type as PublishField["type"], value: null })),
    ];
    await writeTemplate(db, templateBatch, uid, b.keyword, shape);
  }
  await templateBatch.commit();

  const roots = [...new Set(plan.blocks.map((b) => {
    let cur: PlannedBlock | undefined = b;
    let top = b.ref;
    while (cur) {
      top = cur.ref;
      const p: string | null = cur.parent;
      if (p == null) break;
      cur = plan.blocks.find((x) => x.ref === p);
      if (!cur) { top = p; break; }
    }
    return realId(top)!;
  }))];

  return { created: plan.blocks.length, reused: plan.reused, merged: plan.merged, skipped: plan.skipped, rootIds: roots };
});
