import { getFirestore, FieldValue, Timestamp } from "firebase-admin/firestore";
import { fail, REGION, callable } from "./common.js";
import { perDay, perMinute, rateLimit } from "./ratelimit.js";

type FieldType =
  | { kind: "text" }
  | { kind: "url" }
  | { kind: "items" }
  | { kind: "percent" }
  | { kind: "number" }
  | { kind: "score"; max: number }
  | { kind: "money"; code: string }
  | { kind: "table"; rows: number; cols: number }
  | { kind: "place" }
  | { kind: "block" }
  /** 상위 자료형: 이 블록이 속한 블록 하나(2026-11-09). 값 모양은 블록 자료형과 같다. */
  | { kind: "parent" }
  /** 날짜(2026-11-10). 값은 `YYYY/MM/DD` 글자. */
  | { kind: "date" }
  /** 체크(2026-11-13): 값은 true/false. */
  | { kind: "check" }
  /** 단일·다중 선택(2026-11-18, scope-fields.md). 옵션·색·하위에서도 사용은 주인 칸에만. */
  | { kind: "choice" | "choices"; options?: string[]; scope?: "subtree"; colors?: Record<string, string> };

/** `YYYY/MM/DD`(또는 `-`, `.`로 나눈 것)이고 실제 있는 날짜면 `YYYY/MM/DD`로, 아니면 null. */
/** 체크 값(2026-11-13): true, "네", "true", "예", "y"(대소문자 무시)면 true, 나머지는 false. */
export function checkValue(value: unknown): boolean {
  if (typeof value === "boolean") return value;
  if (typeof value === "string") return ["네", "true", "예", "y", "yes", "o"].includes(value.trim().toLowerCase());
  return false;
}

export function dateValue(value: unknown): string | null {
  // 기간(2026-11-11): `YYYY/MM/DD` 하루 또는 `YYYY/MM/DD~YYYY/MM/DD`. 끝은 `MM/DD`나 `DD`로 줄여 써도 된다.
  if (typeof value !== "string") return null;
  const norm = value.trim().replace(/[–—]/g, "~").replace(/\s+-\s+/g, "~");
  const parts = norm.split("~").map((p) => p.trim());
  if (parts.length > 2) return null;
  const start = oneDate(parts[0]);
  if (!start) return null;
  if (parts.length === 1 || !parts[1]) return fmtDate(start);
  const end = endDate(parts[1], start);
  if (!end || end.getTime() < start.getTime()) return null;
  return end.getTime() === start.getTime() ? fmtDate(start) : `${fmtDate(start)}~${fmtDate(end)}`;
}

function makeDate(y: number, mo: number, d: number): Date | null {
  const t = new Date(Date.UTC(y, mo - 1, d));
  return t.getUTCFullYear() === y && t.getUTCMonth() === mo - 1 && t.getUTCDate() === d ? t : null;
}

function oneDate(s: string): Date | null {
  const m = /^(\d{4})[/.-](\d{1,2})[/.-](\d{1,2})$/.exec(s) ?? /^(\d{4})(\d{2})(\d{2})$/.exec(s);
  return m ? makeDate(Number(m[1]), Number(m[2]), Number(m[3])) : null;
}

function endDate(s: string, start: Date): Date | null {
  const full = oneDate(s);
  if (full) return full;
  const md = /^(\d{1,2})[/.-](\d{1,2})$/.exec(s);
  if (md) return makeDate(start.getUTCFullYear(), Number(md[1]), Number(md[2]));
  const d = /^(\d{1,2})$/.exec(s);
  if (d) return makeDate(start.getUTCFullYear(), start.getUTCMonth() + 1, Number(d[1]));
  return null;
}

function fmtDate(t: Date): string {
  return `${t.getUTCFullYear()}/${String(t.getUTCMonth() + 1).padStart(2, "0")}/${String(t.getUTCDate()).padStart(2, "0")}`;
}

/** 예전에 쓰던 pct·num·pairs도 받아 db.md 이름으로 저장한다. 검색 색인 꼬리표는 바꾸지 않는다. */
export function storedFields(fields: PublishField[]): PublishField[] {
  return fields.map((field) => {
    const type = field.type as { kind: string; max?: number; code?: string; rows?: number; cols?: number };
    if (type.kind === "url" || type.kind === "link") return { ...field, type: { kind: "url" } };
    if (type.kind === "pct" || type.kind === "percent") return { ...field, type: { kind: "percent" } };
    if (type.kind === "num" || type.kind === "number") return { ...field, type: { kind: "number" } };
    if (type.kind === "pairs" || type.kind === "table") {
      return { ...field, type: { kind: "table", rows: type.rows ?? 2, cols: type.cols ?? 4 } };
    }
    if (type.kind === "place") return { ...field, type: { kind: "place" }, value: placeValue(field.value) };
    if (type.kind === "date") return { ...field, type: { kind: "date" }, value: dateValue(field.value) };
    if (type.kind === "check" || type.kind === "bool") return { ...field, type: { kind: "check" }, value: checkValue(field.value) };
    if (type.kind === "block") return { ...field, type: { kind: "block" }, value: packRefs(blockRefValues(field.value)) };
    if (type.kind === "parent") return { ...field, type: { kind: "parent" }, value: blockRefValue(field.value) };
    if (type.kind === "choice" || type.kind === "choices") return choiceField(field);
    return field;
  });
}

export type PublishField = { key: string; type: FieldType; value: unknown };

export const MAX_OPTIONS = 30;
const OPTION_LEN = 20;
const HEX = /^#[0-9A-Fa-f]{6}$/;

/** 선택 칸 정리(2026-11-18): 옵션은 30개·20자까지, 색은 `#RRGGBB`만. 옵션이 있으면 값도 옵션 안에서만. */
export function choiceField(field: PublishField): PublishField {
  const raw = field.type as { kind: "choice" | "choices"; options?: unknown; scope?: unknown; colors?: unknown };
  const options = Array.isArray(raw.options)
    ? [...new Set(raw.options.filter((o): o is string => typeof o === "string").map((o) => [...o.trim()].slice(0, OPTION_LEN).join("")).filter((o) => o))].slice(0, MAX_OPTIONS)
    : [];
  const type: { kind: "choice" | "choices"; options?: string[]; scope?: "subtree"; colors?: Record<string, string> } = { kind: raw.kind };
  if (options.length) type.options = options;
  if (raw.scope === "subtree") type.scope = "subtree";
  if (raw.colors && typeof raw.colors === "object") {
    const colors: Record<string, string> = {};
    for (const [k, v] of Object.entries(raw.colors as Record<string, unknown>)) {
      if (options.includes(k) && typeof v === "string" && HEX.test(v)) colors[k] = v.toUpperCase();
    }
    if (Object.keys(colors).length) type.colors = colors;
  }
  const ok = (v: unknown): v is string => typeof v === "string" && v.trim() !== "" && (!options.length || options.includes(v));
  const value = raw.kind === "choice"
    ? (ok(field.value) ? field.value : null)
    : Array.isArray(field.value) ? [...new Set(field.value.filter(ok))] : null;
  return { key: field.key, type, value };
}

/** 장소 값은 정한 칸만 남긴다(db.md). 이름이 없으면 값 비움. kakaoId가 없으면 확인 안 된 장소. */
export function placeValue(value: unknown): Record<string, unknown> | null {
  if (typeof value === "string") return value.trim() ? { name: value.trim().slice(0, 100) } : null;
  const v = (value ?? {}) as Record<string, unknown>;
  const name = typeof v.name === "string" ? v.name.trim().slice(0, 100) : "";
  if (!name) return null;
  const out: Record<string, unknown> = { name };
  // 카카오 숫자 id, 또는 구글 장소 `g:` + id(2026-11-22).
  if (typeof v.kakaoId === "string" && (/^\d{1,20}$/.test(v.kakaoId) || /^g:[A-Za-z0-9_-]{1,300}$/.test(v.kakaoId))) out.kakaoId = v.kakaoId;
  if (typeof v.address === "string") out.address = v.address.slice(0, 200);
  if (typeof v.area === "string") out.area = v.area.slice(0, 100);
  if (typeof v.category === "string") out.category = v.category.slice(0, 100);
  if (typeof v.x === "number" && Number.isFinite(v.x)) out.x = v.x;
  if (typeof v.y === "number" && Number.isFinite(v.y)) out.y = v.y;
  return out;
}
/** 블록 자료형 한 칸에 가리킬 수 있는 블록 수(2026-11-09). */
export const MAX_REFS = 10;

/** 블록 자료형 값을 목록으로 읽는다. 예전 하나짜리 값(글자, 객체)도 목록 하나로 읽는다. */
export function blockRefValues(value: unknown): Record<string, unknown>[] {
  const list = Array.isArray(value) ? value : value == null ? [] : [value];
  const out: Record<string, unknown>[] = [];
  for (const item of list) {
    const ref = blockRefValue(item);
    if (ref) out.push(ref);
  }
  return out;
}

/** 저장 모양: 없으면 null, 하나면 객체(예전 앱도 읽음), 여럿이면 목록. */
export function packRefs(refs: Record<string, unknown>[]): unknown {
  if (refs.length === 0) return null;
  return refs.length === 1 ? refs[0] : refs;
}

/**
 * 링크 칸 규칙. 상위 자료형 칸은 한 블록에 하나, 상위 값은 블록 하나, 블록 자료형 한 칸은 10개까지.
 * 어기면 이유를, 맞으면 null.
 */
export function linkFieldProblem(fields: PublishField[]): { key: string; reason: "parent_many" | "refs_many" } | null {
  let parents = 0;
  for (const f of fields) {
    const kind = (f.type as { kind?: string } | undefined)?.kind;
    if (kind === "parent") {
      parents += 1;
      if (parents > 1 || (Array.isArray(f.value) && f.value.length > 1)) return { key: f.key, reason: "parent_many" };
    }
    if (kind === "block" && Array.isArray(f.value) && f.value.length > MAX_REFS) return { key: f.key, reason: "refs_many" };
  }
  return null;
}

/** 요약(preview)에 쓸 값 글자. 블록·상위·장소는 글자(label, name)로. */
export function previewText(value: unknown): string | null {
  if (value == null) return null;
  const one = (v: unknown): string => {
    if (v && typeof v === "object" && !Array.isArray(v)) {
      const o = v as Record<string, unknown>;
      if (typeof o.label === "string") return o.label;
      if (typeof o.name === "string") return o.name;
      if (typeof o.k === "string") return `${o.k}=${String(o.v ?? "")}`;
    }
    return String(v);
  };
  return Array.isArray(value) ? value.map(one).join(", ") : one(value);
}

/**
 * 블록 자료형 값은 정한 칸만 남긴다(db.md, 2026-11-06). 글자(label)가 없으면 값 비움.
 * blockId가 없으면 확인 안 된 블록. keyword·title·ownerId는 resolveBlockRefs가 원본 블록에서 채운다.
 */
export function blockRefValue(value: unknown): Record<string, unknown> | null {
  if (typeof value === "string") return value.trim() ? { label: value.trim().slice(0, 120) } : null;
  const v = (value ?? {}) as Record<string, unknown>;
  const label = typeof v.label === "string" ? v.label.trim().slice(0, 120) : "";
  if (!label) return null;
  const out: Record<string, unknown> = { label };
  if (typeof v.blockId === "string" && v.blockId && !v.blockId.includes("/")) out.blockId = v.blockId;
  for (const k of ["keyword", "title", "ownerId"]) {
    if (typeof v[k] === "string") out[k] = (v[k] as string).slice(0, 120);
  }
  return out;
}

/**
 * 블록 자료형 칸이 가리킨 블록을 확인한다. 있고(지워지지 않음) 공개이거나 내 것이면 keyword·title·ownerId를
 * 원본에서 다시 적는다. 아니면 blockId를 빼서 확인 안 된 블록으로 내린다(명세 "블록 자료형").
 */
export async function resolveBlockRefs(
  read: (blockId: string) => Promise<{ exists: boolean; data?: Record<string, unknown> }>,
  uid: string,
  fields: PublishField[],
  /** 남의 블록을 상위로 둘 수 있는가(공유 묶음에서 편집 권한, 2026-11-13). 없으면 내 블록만. */
  parentOk?: (data: Record<string, unknown>) => Promise<boolean>,
): Promise<PublishField[]> {
  const resolveOne = async (value: Record<string, unknown>, kind: string): Promise<Record<string, unknown>> => {
    if (typeof value.blockId !== "string") return value;
    const snap = await read(value.blockId);
    const data = snap.data ?? {};
    const owner = typeof data.ownerId === "string" ? data.ownerId : "";
    // 상위는 내 블록(공유 묶음이면 내가 쓸 수 있는 묶음의 블록). 블록 자료형은 내 블록이나 남의 공개 블록.
    const readable = snap.exists && owner !== "" && (
      owner === uid
      || (kind === "block" && data.visibility === "public")
      || (kind === "parent" && parentOk != null && await parentOk(data))
    );
    if (!readable) {
      const { blockId: _drop, keyword: _k, title: _t, ownerId: _o, ...rest } = value;
      return rest;
    }
    return {
      ...value,
      keyword: typeof data.keyword === "string" ? data.keyword : "",
      title: typeof data.title === "string" ? data.title : "",
      ownerId: owner,
    };
  };
  const out: PublishField[] = [];
  for (const field of fields) {
    const kind = (field.type as { kind: string }).kind;
    if (kind === "parent") {
      const value = blockRefValue(Array.isArray(field.value) ? field.value[0] : field.value);
      out.push({ ...field, value: value ? await resolveOne(value, kind) : null });
      continue;
    }
    if (kind === "block") {
      const refs: Record<string, unknown>[] = [];
      for (const ref of blockRefValues(field.value).slice(0, MAX_REFS)) refs.push(await resolveOne(ref, kind));
      out.push({ ...field, value: packRefs(refs) });
      continue;
    }
    out.push(field);
  }
  return out;
}

type TemplateField = { key: string; type: FieldType; tableKeys?: string[] };

/** 테이블 값 [{k, v}]의 키들(빈 키는 뺌). 테이블이 아니면 []. */
export function tableKeysOf(field: PublishField): string[] {
  const kind = (field.type as { kind: string }).kind;
  if (kind !== "table" && kind !== "pairs") return [];
  if (!Array.isArray(field.value)) return [];
  const keys: string[] = [];
  for (const pair of field.value) {
    const k = (pair as { k?: unknown })?.k;
    if (typeof k === "string" && k.trim().length > 0 && !keys.includes(k.trim())) keys.push(k.trim());
  }
  return keys;
}
type PublishFrame =
  | { kind: "photo"; path: string; caption?: string }
  | {
      kind: "newBlock";
      localId: string;
      blockId: string;
      keyword: string;
      title: string;
      fields: PublishField[];
      /** 복사해 고친 블록이면 원작 블록 id. */
      forkOf?: string;
      /** 이름이 같은 내 블록이 있어도 같은 기록으로 추가(2026-11-10). */
      asRecord?: boolean;
    }
  | { kind: "link"; blockId: string };

type PublishRequest = {
  postId: string;
  title: string;
  body: string;
  visibility: "public" | "private";
  frames: PublishFrame[];
};

type WireBlock = { id: string; keyword: string; title: string; fields: PublishField[]; forkOf?: string; asRecord?: boolean };

/**
 * api.md 발행 요청. frames는 `{photo}` 또는 `{block}`, 새로 발행하는 블록은 `blocks`에 있다.
 * 양식에 더할 키는 요청에 없고, 서버가 내 양식과 비교해 계산한다.
 */
/**
 * 이번 글의 새 블록들로 키워드마다 다음 양식을 만든다. 같은 키워드의 블록이 여럿이면 장 줄에서 마지막 블록이 가장 최근이다.
 * 양식은 그 블록의 칸 구성 그대로(순서 유지)이고, 뺀 칸은 남기지 않는다.
 */
export function nextTemplates(frames: PublishRequest["frames"]): Map<string, TemplateField[]> {
  const out = new Map<string, TemplateField[]>();
  for (const frame of frames) {
    if (frame.kind !== "newBlock" || !frame.keyword) continue;
    const list: TemplateField[] = [];
    for (const field of storedFields(frame.fields)) {
      if (list.some((item) => item.key === field.key)) continue;
      const keys = tableKeysOf(field);
      list.push(keys.length > 0 ? { key: field.key, type: field.type, tableKeys: keys } : { key: field.key, type: field.type });
    }
    out.set(frame.keyword, list);
  }
  return out;
}

/** 저장된 양식과 다음 양식이 같으면 쓰지 않는다. */
export function sameTemplate(stored: TemplateField[], next: TemplateField[]): boolean {
  const norm = (list: TemplateField[]) => JSON.stringify(list.map((f) => [f.key, f.type, f.tableKeys ?? []]));
  return norm(stored) === norm(next);
}

/** 키워드 규칙(명세 "키워드"): 20자까지, 띄어쓰기와 # @ , : 없음. 숫자로 시작하거나 숫자만이어도 된다(2026-11-11). */
export function keywordProblem(keyword: string): string | null {
  const k = keyword.trim();
  if (!k) return "keyword_empty";
  if ([...k].length > 20) return "keyword_long";
  if (/[\s#@,:]/.test(k)) return "keyword_char";
  return null;
}

/** 키워드마다 아카이브 번호 count개를 트랜잭션으로 받아 첫 번호를 돌려준다. */
export async function allocateArchiveNos(
  db: FirebaseFirestore.Firestore,
  uid: string,
  keyword: string,
  count: number,
): Promise<number> {
  const counterRef = db.collection("users").doc(uid).collection("archive").doc(keyword);
  return db.runTransaction(async (tx) => {
    const snap = await tx.get(counterRef);
    const last = (snap.get("lastArchiveNo") as number | undefined) ?? 0;
    tx.set(counterRef, { keyword, lastArchiveNo: last + count, updatedAt: FieldValue.serverTimestamp() });
    return last + 1;
  });
}

/** 블록 하나의 칸으로 그 키워드의 양식을 덮어쓴다(바뀐 게 있을 때만). */
export async function writeTemplate(
  db: FirebaseFirestore.Firestore,
  batch: FirebaseFirestore.WriteBatch,
  uid: string,
  keyword: string,
  fields: PublishField[],
): Promise<void> {
  const next = nextTemplates([{ kind: "newBlock", localId: keyword, blockId: keyword, keyword, title: "", fields }]).get(keyword) ?? [];
  const templateRef = db.collection("users").doc(uid).collection("templates").doc(keyword);
  const templateSnap = await templateRef.get();
  const stored = ((templateSnap.get("fields") as TemplateField[]) ?? []);
  if (!templateSnap.exists) {
    batch.set(templateRef, { keyword, fields: next, updatedAt: FieldValue.serverTimestamp() });
  } else if (!sameTemplate(stored, next)) {
    batch.set(templateRef, { fields: next, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
  }
}

/** 블록의 상위 자료형 칸 수. 한 블록에 하나만 둘 수 있다. */
export function parentFieldCount(fields: PublishField[]): number {
  return fields.filter((f) => (f.type as { kind?: string } | undefined)?.kind === "parent").length;
}

/** 칸들에서 상위 블록 id(확인된 것만). */
export function parentIdOf(fields: PublishField[]): string | null {
  const f = fields.find((x) => (x.type as { kind?: string } | undefined)?.kind === "parent");
  const v = f ? blockRefValue(f.value) : null;
  return v && typeof v.blockId === "string" ? v.blockId : null;
}

/**
 * 상위를 따라 올라가다 자기 자신을 만나면 순환이다. 50단계까지만 본다.
 * parentOf는 이번 요청의 블록이면 요청의 칸으로, 아니면 저장된 블록으로 상위 id를 돌려준다.
 */
/** 상위·하위 단계 수 한도(2026-11-14, CSV 계층과 같게). 맨 위 기록이 1단계. */
export const MAX_DEPTH = 8;

/** [firstParent] 아래에 둘 기록의 단계(맨 위가 1). 순환이면 거기서 멈춘다. */
export async function depthUnder(firstParent: string | null, parentOf: (id: string) => Promise<string | null>): Promise<number> {
  const seen = new Set<string>();
  let depth = 1;
  let cur = firstParent;
  while (cur && depth <= MAX_DEPTH + 1 && !seen.has(cur)) {
    seen.add(cur);
    depth++;
    cur = await parentOf(cur);
  }
  return depth;
}

/** [blockId]부터 가장 깊은 하위까지 단계 수(자기만 있으면 1). MAX_DEPTH + 1에서 멈춘다. */
export async function heightOf(blockId: string, childrenOf: (id: string) => Promise<string[]>): Promise<number> {
  const seen = new Set<string>([blockId]);
  let level = [blockId];
  let height = 1;
  while (height <= MAX_DEPTH) {
    const next: string[] = [];
    for (const id of level) for (const c of await childrenOf(id)) if (!seen.has(c)) { seen.add(c); next.push(c); }
    if (next.length === 0) break;
    height++;
    level = next;
  }
  return height;
}

export async function hasParentCycle(
  blockId: string,
  firstParent: string | null,
  parentOf: (id: string) => Promise<string | null>,
): Promise<boolean> {
  const seen = new Set<string>();
  let cur = firstParent;
  for (let i = 0; cur && i < 50; i++) {
    if (cur === blockId) return true;
    if (seen.has(cur)) return false;
    seen.add(cur);
    cur = await parentOf(cur);
  }
  return false;
}

export function readPublishRequest(data: unknown): PublishRequest {
  if (!data || typeof data !== "object") {
    throw fail("invalid-argument", "post_invalid");
  }
  const d = data as Record<string, unknown>;
  if (typeof d.postId !== "string" || !d.postId || d.postId.includes("/")) {
    throw fail("invalid-argument", "bad_id", { items: [{ id: String(d.postId ?? "") }] });
  }
  if (typeof d.title !== "string" || typeof d.body !== "string") {
    throw fail("invalid-argument", "post_invalid");
  }
  if (d.visibility !== "public" && d.visibility !== "private") {
    throw fail("invalid-argument", "post_invalid");
  }
  if (!Array.isArray(d.frames)) {
    throw fail("invalid-argument", "post_invalid");
  }
  const blocks = new Map<string, WireBlock>();
  if (d.blocks != null) {
    if (!Array.isArray(d.blocks)) throw fail("invalid-argument", "post_invalid");
    for (const raw of d.blocks) {
      if (!raw || typeof raw !== "object") throw fail("invalid-argument", "post_invalid");
      const block = raw as Record<string, unknown>;
      if (typeof block.id !== "string" || !block.id || block.id.includes("/")) {
        throw fail("invalid-argument", "bad_id", { items: [{ id: String(block.id ?? "") }] });
      }
      if (typeof block.keyword !== "string" || typeof block.title !== "string" || !Array.isArray(block.fields)) {
        throw fail("invalid-argument", "invalid_block", { items: [{ blockId: block.id }] });
      }
      const linkProblem = linkFieldProblem(block.fields as PublishField[]);
      if (linkProblem) {
        throw fail("invalid-argument", "invalid_block", { items: [{ blockId: block.id, key: linkProblem.key, problem: linkProblem.reason }] });
      }
      if (block.forkOf != null && (typeof block.forkOf !== "string" || !block.forkOf || block.forkOf.includes("/"))) {
        throw fail("invalid-argument", "bad_id", { items: [{ id: String(block.forkOf) }] });
      }
      blocks.set(block.id, {
        id: block.id,
        keyword: block.keyword,
        title: block.title,
        fields: block.fields as PublishField[],
        ...(typeof block.forkOf === "string" ? { forkOf: block.forkOf } : {}),
        ...(block.asRecord === true ? { asRecord: true } : {}),
      });
    }
  }
  const frames: PublishFrame[] = [];
  for (const raw of d.frames) {
    if (!raw || typeof raw !== "object") throw fail("invalid-argument", "post_invalid");
    const frame = raw as Record<string, unknown>;
    if (typeof frame.photo === "string") {
      // 사진 캡션(40자, 한 줄). 비면 없음.
      const caption = typeof frame.caption === "string"
        ? [...frame.caption.replace(/\s*\n\s*/g, " ").trim()].slice(0, 40).join("")
        : "";
      frames.push(caption ? { kind: "photo", path: frame.photo, caption } : { kind: "photo", path: frame.photo });
      continue;
    }
    if (typeof frame.block === "string") {
      const owned = blocks.get(frame.block);
      if (owned) {
        frames.push({
          kind: "newBlock",
          localId: owned.id,
          blockId: owned.id,
          keyword: owned.keyword,
          title: owned.title,
          fields: owned.fields,
          ...(owned.forkOf ? { forkOf: owned.forkOf } : {}),
          ...(owned.asRecord ? { asRecord: true } : {}),
        });
      } else {
        frames.push({ kind: "link", blockId: frame.block });
      }
      continue;
    }
    throw fail("invalid-argument", "post_invalid");
  }
  for (const id of blocks.keys()) {
    if (!frames.some((frame) => frame.kind === "newBlock" && frame.blockId === id)) {
      throw fail("invalid-argument", "post_invalid", { items: [{ blockId: id }] });
    }
  }
  return {
    postId: d.postId,
    title: d.title,
    body: d.body,
    visibility: d.visibility,
    frames,
  };
}

function validate(req: PublishRequest) {
  if (!req.title.trim() && !req.body.trim() && req.frames.length === 0) {
    throw fail("invalid-argument", "post_invalid");
  }
  const photos = req.frames.filter((f) => f.kind === "photo");
  // 명세: 한 글의 사진은 10장까지(2026-11-02에 5 → 10).
  if (photos.length > 10) throw fail("invalid-argument", "post_invalid");
  const blocks = req.frames.filter((f) => f.kind === "newBlock" || f.kind === "link");
  if (blocks.length > 20) throw fail("invalid-argument", "post_invalid");
  for (const frame of req.frames) {
    if (frame.kind === "photo" && !frame.path) {
      throw fail("failed-precondition", "photo_missing");
    }
    if (frame.kind === "newBlock") {
      if (!frame.keyword.trim() || !frame.title.trim()) {
        throw fail("invalid-argument", "invalid_block", { items: [{ blockId: frame.blockId }] });
      }
    }
    if (frame.kind === "link" && !frame.blockId) {
      throw fail("permission-denied", "block_unavailable");
    }
  }
}

/** 사진은 `users/{uid}/posts/{postId}/파일`만 받는다. */
export function photoOwned(uid: string, postId: string, path: string): boolean {
  const prefix = `users/${uid}/posts/${postId}/`;
  if (!path.startsWith(prefix)) return false;
  const name = path.slice(prefix.length);
  return name.length > 0 && !name.includes("/");
}

function previewFields(fields: PublishField[]) {
  return fields.slice(0, 3).map((f) => ({
    key: f.key,
    value: previewText(f.value),
  }));
}

/**
 * 앱 발행·재발행. 수정이면 주인 확인 후 빠진 links를 지우고 frames를 맞춘다.
 */
export const publishPost = callable({}, async (request) => {
  if (!request.auth?.uid) {
    throw fail("unauthenticated", "unauthenticated");
  }
  await rateLimit(request.auth.uid, "publishPost", [perMinute(5), perDay(50)]);
  const uid = request.auth.uid;
  const req = readPublishRequest(request.data);
  validate(req);

  const db = getFirestore();
  const postId = req.postId;
  const postSnap = await db.collection("posts").doc(postId).get();
  const editing = postSnap.exists;
  let keepPublishedAt: Timestamp | FieldValue = FieldValue.serverTimestamp();

  if (editing) {
    if (postSnap.get("authorId") !== uid) {
      throw fail("permission-denied", "not_owner");
    }
    keepPublishedAt = postSnap.get("publishedAt") ?? FieldValue.serverTimestamp();
  }
  for (const frame of req.frames) {
    if (frame.kind === "photo" && !photoOwned(uid, postId, frame.path)) {
      throw fail("failed-precondition", "photo_missing", { items: [{ path: frame.path }] });
    }
  }

  // 상위 순환 검사(2026-11-09). 이번 글의 새 블록끼리도 본다.
  {
    const inRequest = new Map<string, PublishField[]>();
    for (const frame of req.frames) if (frame.kind === "newBlock") inRequest.set(frame.blockId, frame.fields);
    const parentOf = async (id: string): Promise<string | null> => {
      const local = inRequest.get(id);
      if (local) return parentIdOf(local);
      const s = await db.collection("blocks").doc(id).get();
      return s.exists ? parentIdOf(((s.get("fields") as PublishField[]) ?? [])) : null;
    };
    for (const [id, fields] of inRequest) {
      if (await hasParentCycle(id, parentIdOf(fields), parentOf)) {
        throw fail("failed-precondition", "parent_cycle", { items: [{ blockId: id }] });
      }
      if (await depthUnder(parentIdOf(fields), parentOf) > MAX_DEPTH) {
        throw fail("failed-precondition", "too_deep", { items: [{ blockId: id }] });
      }
    }
  }

  const blockIds: { localId: string; blockId: string }[] = [];
  const batch = db.batch();
  const listable = req.visibility === "public";
  const keywords = new Set<string>();
  const nextLinkBlockIds = new Set<string>();
  // 아카이브 번호(db.md blocks.archiveNo): 주인이 이 키워드로 발행한 몇 번째 블록인가.
  // 처음 발행할 때 한 번 매기고, 다시 발행해도 바꾸지 않는다.
  const archiveNos = new Map<string, number | null>();
  const freshByKeyword = new Map<string, string[]>();

  for (const frame of req.frames) {
    if (frame.kind !== "link") continue;
    const snap = await db.collection("blocks").doc(frame.blockId).get();
    if (!snap.exists) {
      throw fail("permission-denied", "block_unavailable", { items: [{ blockId: frame.blockId }] });
    }
    const ownerId = snap.get("ownerId") as string;
    const visibility = snap.get("visibility") as string;
    if (ownerId !== uid && visibility !== "public") {
      throw fail("permission-denied", "block_unavailable", { items: [{ blockId: frame.blockId }] });
    }
  }

  for (const frame of req.frames) {
    if (frame.kind !== "newBlock") continue;
    const blockId = frame.blockId;
    blockIds.push({ localId: frame.localId, blockId });
    nextLinkBlockIds.add(blockId);
    keywords.add(frame.keyword);
    const nameKey = `${uid}_${frame.keyword}_${frame.title}`;
    const nameRef = db.collection("blockNames").doc(nameKey);
    const nameSnap = await nameRef.get();
    if (nameSnap.exists && nameSnap.get("blockId") !== blockId && !frame.asRecord) {
      throw fail("already-exists", "name_taken", {
        items: [{ blockId, existingBlockId: nameSnap.get("blockId") }],
      });
    }

    // 복사해 고친 블록(2026-11-05): 원작은 있고, 공개이거나 내 것이어야 한다. 원작자를 함께 적는다.
    let forkOf: { blockId: string; ownerId: string } | null = null;
    if (frame.forkOf) {
      const source = await db.collection("blocks").doc(frame.forkOf).get();
      const sourceOwner = source.get("ownerId") as string | undefined;
      if (!source.exists || !sourceOwner || (sourceOwner !== uid && source.get("visibility") !== "public")) {
        throw fail("permission-denied", "block_unavailable", { items: [{ blockId: frame.forkOf }] });
      }
      forkOf = { blockId: frame.forkOf, ownerId: sourceOwner };
    }

    let version = 1;
    {
      const prev = await db.collection("blocks").doc(blockId).get();
      if (prev.exists) {
        if (prev.get("ownerId") !== uid) {
          throw fail("permission-denied", "not_owner", { items: [{ blockId }] });
        }
        version = ((prev.get("version") as number) ?? 1) + 1;
        archiveNos.set(blockId, (prev.get("archiveNo") as number | undefined) ?? null);
        batch.set(
          db.collection("blocks").doc(blockId).collection("versions").doc(String(version - 1)),
          {
            title: prev.get("title"),
            fields: prev.get("fields"),
            savedAt: FieldValue.serverTimestamp(),
          },
        );
      }
    }

    const fields = storedFields(
      await resolveBlockRefs(
        async (id) => {
          const s = await db.collection("blocks").doc(id).get();
          return { exists: s.exists, data: s.data() };
        },
        uid,
        frame.fields,
      ),
    );
    batch.set(
      db.collection("blocks").doc(blockId),
      {
        ownerId: uid,
        keyword: frame.keyword,
        title: frame.title,
        titleKey: frame.title,
        fields,
        // 상위 블록 id(확인된 내 블록만). 상위를 지울 때 자식을 찾는 데 쓴다(2026-11-09).
        parentId: parentIdOf(fields),
        visibility: req.visibility,
        moderation: "normal",
        listable,
        originPostId: postId,
        version,
        updatedAt: FieldValue.serverTimestamp(),
        ...(version === 1 ? { createdAt: FieldValue.serverTimestamp(), ownerViewLinkCount: 1, foreignLinkCount: 0 } : {}),
        // 원작 표시는 처음 발행할 때만 적고, 다시 발행해도 바꾸지 않는다.
        ...(version === 1 && forkOf ? { forkOf } : {}),
      },
      { merge: true },
    );
    if (version === 1) {
      // 새 블록. 장 줄 순서대로 번호를 받는다(아래에서 키워드마다 한꺼번에).
      const list = freshByKeyword.get(frame.keyword) ?? [];
      list.push(blockId);
      freshByKeyword.set(frame.keyword, list);
    }
    batch.set(nameRef, {
      blockId,
      ownerId: uid,
      keyword: frame.keyword,
      title: frame.title,
    });
  }

  // 키워드마다 users/{uid}/archive/{키워드}.lastArchiveNo를 트랜잭션으로 올려 번호를 받는다.
  // 양식(templates)과 따로 둔다: 양식은 사용자가 지울 수 있고, 지우면 번호가 1부터 다시 매겨지기 때문.
  // 같은 사람이 동시에 두 글을 발행해도 번호가 겹치지 않는다. 발행이 뒤에서 실패하면 번호가 하나 비는 것은 받아들인다.
  for (const [keyword, ids] of freshByKeyword) {
    const counterRef = db.collection("users").doc(uid).collection("archive").doc(keyword);
    const start = await db.runTransaction(async (tx) => {
      const snap = await tx.get(counterRef);
      const last = (snap.get("lastArchiveNo") as number | undefined) ?? 0;
      tx.set(counterRef, { keyword, lastArchiveNo: last + ids.length, updatedAt: FieldValue.serverTimestamp() });
      return last + 1;
    });
    ids.forEach((id, i) => {
      archiveNos.set(id, start + i);
      batch.set(db.collection("blocks").doc(id), { archiveNo: start + i }, { merge: true });
    });
  }

  const postFrames: Record<string, unknown>[] = [];
  for (const frame of req.frames) {
    if (frame.kind === "photo") {
      postFrames.push(frame.caption ? { kind: "photo", path: frame.path, caption: frame.caption } : { kind: "photo", path: frame.path });
      continue;
    }
    if (frame.kind === "link") {
      nextLinkBlockIds.add(frame.blockId);
      const snap = await db.collection("blocks").doc(frame.blockId).get();
      keywords.add((snap.get("keyword") as string) ?? "");
      postFrames.push({
        kind: "block",
        blockId: frame.blockId,
        summary: {
          keyword: snap.get("keyword"),
          title: snap.get("title"),
          ownerId: snap.get("ownerId"),
          preview: previewFields(((snap.get("fields") as PublishField[]) ?? []).slice(0, 3)),
          visibility: snap.get("visibility"),
          moderation: snap.get("moderation") ?? "normal",
          version: snap.get("version") ?? 1,
          archiveNo: snap.get("archiveNo") ?? null,
        },
      });
      batch.set(
        db.collection("links").doc(`${postId}_${frame.blockId}`),
        {
          postId,
          blockId: frame.blockId,
          postAuthorId: uid,
          blockOwnerId: snap.get("ownerId"),
          publishedHere: false,
          postListable: listable,
          createdAt: FieldValue.serverTimestamp(),
        },
        { merge: true },
      );
      continue;
    }
    const mapped = blockIds.find((b) => b.localId === frame.localId)!;
    postFrames.push({
      kind: "block",
      blockId: mapped.blockId,
      summary: {
        keyword: frame.keyword,
        title: frame.title,
        ownerId: uid,
        preview: previewFields(frame.fields),
        visibility: req.visibility,
        moderation: "normal",
        version: 1,
        archiveNo: archiveNos.get(mapped.blockId) ?? null,
      },
    });
    batch.set(
      db.collection("links").doc(`${postId}_${mapped.blockId}`),
      {
        postId,
        blockId: mapped.blockId,
        postAuthorId: uid,
        blockOwnerId: uid,
        publishedHere: true,
        postListable: listable,
        createdAt: FieldValue.serverTimestamp(),
      },
      { merge: true },
    );
  }

  if (editing) {
    const oldLinks = await db.collection("links").where("postId", "==", postId).get();
    for (const doc of oldLinks.docs) {
      const blockId = doc.get("blockId") as string;
      if (!nextLinkBlockIds.has(blockId)) {
        batch.delete(doc.ref);
      }
    }
  }

  // 양식 = 그 키워드로 가장 최근에 쓴 블록의 칸 구성(2026-11-09). 뺀 칸은 양식에서도 지운다.
  // 테이블 칸은 표 안의 키(tableKeys)도 함께 둔다(2026-11-05). 상위·블록 자료형은 키와 자료형만 남고 값은 남지 않는다.
  for (const [keyword, next] of nextTemplates(req.frames)) {
    const templateRef = db.collection("users").doc(uid).collection("templates").doc(keyword);
    const templateSnap = await templateRef.get();
    const stored = ((templateSnap.get("fields") as TemplateField[]) ?? []);
    if (!templateSnap.exists) {
      batch.set(templateRef, { keyword, fields: next, updatedAt: FieldValue.serverTimestamp() });
    } else if (!sameTemplate(stored, next)) {
      batch.set(templateRef, { fields: next, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    }
  }

  batch.set(
    db.collection("posts").doc(postId),
    {
      authorId: uid,
      title: req.title,
      body: req.body,
      visibility: req.visibility,
      moderation: "normal",
      frames: postFrames,
      keywords: [...keywords].filter(Boolean),
      listable,
      publishedAt: keepPublishedAt,
      updatedAt: FieldValue.serverTimestamp(),
      ...(editing
        ? {}
        : { likeCount: 0, commentCount: 0, bookmarkCount: 0, reactionScore: 0 }),
    },
    { merge: true },
  );

  const response = {
    postId,
    publishedAt: new Date().toISOString(),
    created: !editing,
  };
  await batch.commit();
  return response;
});
