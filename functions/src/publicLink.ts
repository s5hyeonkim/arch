import { randomBytes, randomUUID, createHash } from "node:crypto";
import { getFirestore, FieldValue, type DocumentSnapshot } from "firebase-admin/firestore";
import { getStorage } from "firebase-admin/storage";
import { onRequest } from "firebase-functions/v2/https";
import { logger } from "firebase-functions";
import { fail, REGION, callable } from "./common.js";
import { allowRate, perDay, perMinute, rateLimit } from "./ratelimit.js";

/**
 * 링크로 공개(2026-12-01, 명세 share.md `링크로 공개`).
 * - setPublicLink: 주인만 켜고 끈다. 블록 `publicLink {token, children, at}` + `publicLinks/{token}`.
 * - publicRecord: 호스팅 `/r/{token}` → 앱 상세와 같은 모양의 웹 페이지. 상위는 끊고(안 보냄), 본문은 늘, 하위는 켤 때 고른 대로.
 *   검색 엔진 막기(noindex), 아래 신고(`reports`, reporterId `web`).
 */

export const PUBLIC_BASE = "https://arch-d5077.web.app/r/";
const MAX_RECORDS = 200;
const MAX_DEPTH = 6;

export function newToken(): string {
  return randomBytes(16).toString("base64url");
}

export const setPublicLink = callable({}, async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw fail("unauthenticated", "unauthenticated");
  await rateLimit(uid, "setPublicLink", [perMinute(20), perDay(300)]);
  const data = (request.data ?? {}) as { blockId?: unknown; on?: unknown; children?: unknown };
  const blockId = typeof data.blockId === "string" ? data.blockId : "";
  if (!blockId) throw fail("invalid-argument", "block_invalid");
  const db = getFirestore();
  const ref = db.collection("blocks").doc(blockId);
  const snap = await ref.get();
  if (!snap.exists) throw fail("not-found", "block_missing");
  if (snap.get("ownerId") !== uid) throw fail("permission-denied", "not_owner");
  const old = snap.get("publicLink") as { token?: string } | undefined;
  if (data.on !== true) {
    const batch = db.batch();
    if (old?.token) batch.delete(db.collection("publicLinks").doc(old.token));
    batch.set(ref, { publicLink: FieldValue.delete() }, { merge: true });
    await batch.commit();
    return { blockId, token: null, children: false, url: null };
  }
  const children = data.children === true;
  const token = old?.token || newToken();
  const batch = db.batch();
  batch.set(ref, { publicLink: { token, children, at: FieldValue.serverTimestamp() } }, { merge: true });
  batch.set(db.collection("publicLinks").doc(token), { blockId, ownerId: uid, children, createdAt: FieldValue.serverTimestamp() }, { merge: true });
  await batch.commit();
  return { blockId, token, children, url: PUBLIC_BASE + token };
});

// ---- 웹 페이지 ----

/** 보여 줄 기록 하나(서버가 읽어 다듬은 것). */
export type PublicRecord = {
  id: string;
  keyword: string;
  title: string;
  subtitle: string;
  body: string;
  at: number;
  end: number | null;
  photos: string[];
  fields: { key?: string; type?: { kind?: string; code?: string; unit?: string; max?: number }; value?: unknown }[];
  childIds: string[];
};

export type PublicPage = {
  token: string;
  root: PublicRecord;
  records: Map<string, PublicRecord>;
  /** 종류 → 차례 번호(주인이 고른 색). */
  colors: Record<string, number>;
  /** 범위 밖 링크 타이틀(누를 수 없음). */
  outside: Map<string, string>;
};

/** 앱 `KeywordPalette`와 같은 10색, 같은 차례. */
export const KEYWORD_COLORS = ["#CCE2EE", "#F2D7D9", "#F8F1C8", "#F5D8C6", "#C8DCC8", "#DED7E2", "#C6E6E1", "#D4D9F3", "#DDE9C3", "#EBDFCC"];

/** Java `String.hashCode`(UTF-16, 32비트)와 같은 값. 앱이 고른 색이 없을 때 이름으로 정하는 계산과 맞춘다. */
export function javaHash(s: string): number {
  let h = 0;
  for (let i = 0; i < s.length; i++) h = (Math.imul(31, h) + s.charCodeAt(i)) | 0;
  return h;
}

export function keywordColor(keyword: string, assigned: Record<string, number>): string {
  if (!keyword.trim()) return "#E6E4DF";
  const a = assigned[keyword];
  const i = typeof a === "number" && a >= 0 && a < KEYWORD_COLORS.length ? a : (javaHash(keyword) & 0x7fffffff) % KEYWORD_COLORS.length;
  return KEYWORD_COLORS[i];
}

export function esc(s: string): string {
  return s.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;").replace(/'/g, "&#39;");
}

const WEEK = ["일", "월", "화", "수", "목", "금", "토"];

/** 서울 시간으로 `2026년 4월 2일 목 14:30`, 기간이면 `2026년 4월 2일 ~ 4일`. */
export function whenText(at: number, end: number | null): string {
  const f = (ms: number) => {
    const d = new Date(ms + 9 * 3600_000);
    return { y: d.getUTCFullYear(), m: d.getUTCMonth() + 1, d: d.getUTCDate(), w: WEEK[d.getUTCDay()], hh: d.getUTCHours(), mm: d.getUTCMinutes() };
  };
  const a = f(at);
  if (end == null || end <= at) return `${a.y}년 ${a.m}월 ${a.d}일 ${a.w} ${String(a.hh).padStart(2, "0")}:${String(a.mm).padStart(2, "0")}`;
  const b = f(end);
  if (a.y === b.y && a.m === b.m && a.d === b.d) return `${a.y}년 ${a.m}월 ${a.d}일 ${a.w}`;
  if (a.y === b.y && a.m === b.m) return `${a.y}년 ${a.m}월 ${a.d}일 ~ ${b.d}일`;
  if (a.y === b.y) return `${a.y}년 ${a.m}월 ${a.d}일 ~ ${b.m}월 ${b.d}일`;
  return `${a.y}년 ${a.m}월 ${a.d}일 ~ ${b.y}년 ${b.m}월 ${b.d}일`;
}

export function moneyText(v: number, code = "KRW"): string {
  const n = v.toLocaleString("ko-KR", { maximumFractionDigits: 2 });
  switch (code) {
    case "KRW": return `${n}원`;
    case "JPY": return `${n}엔`;
    case "USD": return `$${n}`;
    case "EUR": return `€${n}`;
    case "CNY": return `${n}위안`;
    default: return `${n} ${code}`;
  }
}

/** 링크 칸 값 → [블록 id, 적힌 이름]. */
function refsOf(value: unknown): { id: string; title: string }[] {
  const list = Array.isArray(value) ? value : value ? [value] : [];
  return list.flatMap((r) => {
    if (r && typeof r === "object") {
      const o = r as Record<string, unknown>;
      const id = typeof o.blockId === "string" ? o.blockId : "";
      const title = typeof o.title === "string" ? o.title : typeof o.label === "string" ? o.label : "";
      return id || title ? [{ id, title }] : [];
    }
    return typeof r === "string" && r.trim() ? [{ id: "", title: r.trim() }] : [];
  });
}

/** 항목 값 하나를 HTML로. 링크는 공개 범위 안이면 그 칸으로, 밖이면 글자만. */
export function valueHtml(f: PublicRecord["fields"][number], page: Pick<PublicPage, "records" | "outside">): string {
  const kind = f.type?.kind ?? "";
  const v = f.value;
  const pill = (s: string) => `<span class="pill">${esc(s)}</span>`;
  switch (kind) {
    case "check":
      return v === true ? `<span class="box on">✓</span>` : `<span class="box"></span>`;
    case "money":
    case "currency":
      return typeof v === "number" ? esc(moneyText(v, f.type?.code ?? "KRW")) : "";
    case "score":
      return typeof v === "number" ? esc(`${v}점`) : "";
    case "pct":
    case "percent":
      return typeof v === "number" ? esc(`${v}%`) : "";
    case "num":
    case "number":
      return typeof v === "number" ? esc(`${v.toLocaleString("ko-KR")}${f.type?.unit ? ` ${f.type.unit}` : ""}`) : "";
    case "items":
    case "list":
    case "choices":
      return Array.isArray(v) ? v.filter((x) => typeof x === "string" && x.trim()).map((x) => pill(x as string)).join(" ") : "";
    case "choice":
      return typeof v === "string" && v.trim() ? pill(v) : "";
    case "place": {
      const o = (v ?? {}) as Record<string, unknown>;
      const name = typeof o.name === "string" ? o.name : "";
      const area = typeof o.area === "string" ? o.area : "";
      return name ? `${esc(name)}${area ? `<span class="faint"> ${esc(area)}</span>` : ""}` : "";
    }
    case "url":
    case "link": {
      const s = typeof v === "string" ? v.trim() : "";
      if (!s) return "";
      const href = /^https?:\/\//i.test(s) ? s : `https://${s}`;
      let host = s;
      try { host = new URL(href).hostname.replace(/^www\./, ""); } catch { /* 그대로 */ }
      return `<a href="${esc(href)}" rel="noopener nofollow ugc" target="_blank">${esc(host)} ↗</a>`;
    }
    case "block":
    case "parent":
      return refsOf(v).map((r) => {
        const inside = r.id ? page.records.get(r.id) : undefined;
        if (inside) return `<a class="ref" href="#r-${esc(inside.id)}">${esc(inside.title)}</a>`;
        const t = r.title || (r.id ? page.outside.get(r.id) ?? "" : "");
        return t ? `<span class="ref off">${esc(t)}</span>` : "";
      }).filter(Boolean).join(", ");
    case "table":
    case "pairs": {
      if (!Array.isArray(v)) return "";
      return v.map((row) => {
        const cells = Array.isArray(row) ? row : row && typeof row === "object" ? Object.values(row as object) : [row];
        return `<div>${cells.map((c) => esc(String(c ?? ""))).join("  ")}</div>`;
      }).join("");
    }
    default:
      return typeof v === "string" ? esc(v) : typeof v === "number" ? esc(String(v)) : "";
  }
}

function recordHtml(r: PublicRecord, page: PublicPage, photoUrl: (p: string) => string, top: boolean): string {
  const color = keywordColor(r.keyword, page.colors);
  const rows = r.fields
    .filter((f) => (f.type?.kind ?? "") !== "parent")
    .map((f) => ({ key: f.key ?? "", html: valueHtml(f, page) }))
    .filter((x) => x.html)
    .map((x) => `<div class="row"><span class="k">${esc(x.key)}</span><span class="v">${x.html}</span></div>`)
    .join("");
  const shots = r.photos.map(photoUrl).filter((u) => u);
  const photos = shots.length
    ? `<div class="photos">${shots.map((u) => `<img src="${esc(u)}" alt="" loading="lazy">`).join("")}</div>`
    : "";
  const kids = r.childIds.map((id) => page.records.get(id)).filter((x): x is PublicRecord => !!x);
  const kidList = kids.length
    ? `<div class="kids"><div class="label">하위 ${kids.length}개</div>${kids.map((k) =>
      `<a class="kid" href="#r-${esc(k.id)}"><i style="background:${keywordColor(k.keyword, page.colors)}"></i><span>${esc(k.title)}</span><b>›</b></a>`).join("")}</div>`
    : "";
  return `<section id="r-${esc(r.id)}" class="${top ? "rec top" : "rec"}">
<div class="band" style="background:${color}"></div>
<div class="inner">
<div class="kw"><span style="background:${color}">@${esc(r.keyword)}</span></div>
<h${top ? 1 : 2} class="title">${esc(r.title)}</h${top ? 1 : 2}>
<div class="when">${esc(whenText(r.at, r.end))}</div>
${r.subtitle ? `<div class="sub">${esc(r.subtitle)}</div>` : ""}
${photos}
${rows ? `<div class="rows">${rows}</div>` : ""}
${r.body ? `<div class="body">${esc(r.body)}</div>` : ""}
${kidList}
</div>
</section>`;
}

const REASONS: [string, string][] = [
  ["spam", "스팸이나 광고"], ["hate", "혐오나 괴롭힘"], ["sexual", "성적인 내용"],
  ["violence", "폭력이나 위험한 행동"], ["impersonation", "사칭이나 저작권 침해"], ["other", "기타"],
];

const CSS = `
:root{--bg:#FBF9F6;--white:#fff;--ink:#1B1C1A;--sub:#6B6862;--faint:#76726C;--line:#EFEDE9;--border:#E3E0DB;--accent:#CDE3EF;--accentInk:#1D4A63;--chip:#EFEDE9}
*{box-sizing:border-box}html{-webkit-text-size-adjust:100%}
body{margin:0;background:var(--bg);color:var(--ink);font:15px/1.6 "Noto Sans KR",system-ui,-apple-system,sans-serif}
a{color:var(--accentInk)}
.wrap{max-width:640px;margin:0 auto;padding:0 0 40px}
.top-bar{display:flex;justify-content:space-between;align-items:center;padding:14px max(16px,env(safe-area-inset-left));font-size:12px;color:var(--faint)}
.top-bar b{font-family:"Gowun Batang",serif;font-size:16px;color:var(--ink);font-weight:700}
.rec{background:var(--white);margin:0 0 14px;border-top:1px solid var(--border);border-bottom:1px solid var(--border)}
@media(min-width:672px){.rec{margin:0 16px 14px;border:1px solid var(--border);border-radius:18px;overflow:hidden}}
.band{height:6px}.inner{padding:16px max(18px,env(safe-area-inset-left)) 18px}
.kw span{display:inline-block;font-size:12px;font-weight:700;padding:1px 9px;border-radius:999px;color:var(--ink)}
.title{font-family:"Gowun Batang",serif;font-weight:700;margin:8px 0 2px;line-height:1.3;text-wrap:balance}
h1.title{font-size:26px}h2.title{font-size:21px}
.when{font-size:13px;color:var(--sub)}.sub{margin-top:6px;color:var(--sub)}
.photos{display:flex;gap:8px;overflow-x:auto;margin:14px -2px 4px;padding:0 2px 4px}
.photos img{height:220px;max-width:85%;border-radius:12px;object-fit:cover;flex:none;background:var(--chip)}
.rows{margin-top:12px;border-top:1px solid var(--line)}
.row{display:flex;gap:12px;justify-content:space-between;align-items:baseline;padding:10px 0;border-bottom:1px solid var(--line)}
.row .k{color:var(--sub);font-size:13px;flex:none;max-width:40%}.row .v{text-align:right;min-width:0;overflow-wrap:anywhere}
.pill{display:inline-block;background:var(--chip);border-radius:999px;padding:1px 9px;font-size:13px;margin:2px 0}
.box{display:inline-block;width:18px;height:18px;border:2px solid #B9B4AC;border-radius:5px;vertical-align:middle;text-align:center;line-height:14px;font-size:12px}
.box.on{background:var(--accentInk);border-color:var(--accentInk);color:#fff}
.faint{color:var(--faint);font-size:12px}.ref.off{color:var(--sub)}
.body{margin-top:16px;white-space:pre-wrap;font-size:15.5px;line-height:1.7;overflow-wrap:anywhere}
.kids{margin-top:18px;border-top:1px solid var(--line);padding-top:10px}.label{font-size:12px;color:var(--faint);margin-bottom:4px}
.kid{display:flex;align-items:center;gap:10px;padding:9px 0;text-decoration:none;color:var(--ink);border-bottom:1px solid var(--line)}
.kid i{width:10px;height:10px;border-radius:50%;flex:none}.kid span{flex:1;font-family:"Gowun Batang",serif;font-weight:700}.kid b{color:var(--faint);font-weight:400}
footer{padding:8px max(18px,env(safe-area-inset-left));font-size:12px;color:var(--faint)}
details{margin-top:6px}summary{cursor:pointer;display:inline}
form{margin-top:10px;background:var(--white);border:1px solid var(--border);border-radius:14px;padding:14px}
form label{display:flex;gap:10px;align-items:center;padding:6px 0;font-size:14px;color:var(--ink)}
textarea{width:100%;min-height:72px;border:1px solid var(--border);border-radius:10px;padding:8px;font:inherit;background:var(--chip)}
button{margin-top:10px;width:100%;padding:12px;border:0;border-radius:12px;background:#D64545;color:#fff;font:600 15px inherit}
.msg{text-align:center;padding:80px 24px;color:var(--sub)}
`;

function shell(title: string, inner: string): string {
  return `<!doctype html><html lang="ko"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<meta name="robots" content="noindex,nofollow,noarchive">
<title>${esc(title)}</title>
<link rel="preconnect" href="https://fonts.googleapis.com"><link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Gowun+Batang:wght@400;700&family=Noto+Sans+KR:wght@400;600&display=swap">
<style>${CSS}</style></head><body><div class="wrap">${inner}</div></body></html>`;
}

export function messagePage(text: string): string {
  return shell("아치", `<div class="msg">${esc(text)}</div>`);
}

export function renderPage(page: PublicPage, photoUrl: (p: string) => string, reported = false): string {
  const order: PublicRecord[] = [];
  const seen = new Set<string>();
  const walk = (r: PublicRecord) => {
    if (seen.has(r.id)) return;
    seen.add(r.id); order.push(r);
    r.childIds.forEach((id) => { const c = page.records.get(id); if (c) walk(c); });
  };
  walk(page.root);
  const report = reported
    ? `<div>신고를 받았어요. 확인 뒤 처리할게요.</div>`
    : `<details><summary>신고</summary><form method="post" action="/r/${esc(page.token)}/report/">
${REASONS.map(([v, l], i) => `<label><input type="radio" name="reason" value="${v}"${i === 0 ? " required" : ""}> ${esc(l)}</label>`).join("")}
<textarea name="note" maxlength="500" placeholder="자세한 내용 (기타는 꼭)"></textarea>
<button type="submit">신고</button></form></details>`;
  return shell(page.root.title, `<div class="top-bar"><b>아치</b><span>링크로 공개된 기록</span></div>
${order.map((r, i) => recordHtml(r, page, photoUrl, i === 0)).join("\n")}
<footer>아치에서 만든 기록이에요  <a href="/terms/">이용약관</a>  <a href="/privacy/">개인정보처리방침</a>${report}</footer>`);
}

function recordOf(doc: DocumentSnapshot): PublicRecord {
  const ts = (k: string) => (doc.get(k) as { toMillis?: () => number } | undefined)?.toMillis?.() ?? null;
  return {
    id: doc.id,
    keyword: String(doc.get("keyword") ?? ""),
    title: String(doc.get("title") ?? ""),
    subtitle: String(doc.get("subtitle") ?? ""),
    body: String(doc.get("body") ?? ""),
    at: ts("recordedAt") ?? ts("createdAt") ?? 0,
    end: ts("recordedEnd"),
    photos: ((doc.get("photos") as unknown[]) ?? []).filter((p): p is string => typeof p === "string"),
    fields: ((doc.get("fields") as PublicRecord["fields"]) ?? []).filter((f) => f && typeof f === "object"),
    childIds: [],
  };
}

/** 공개 범위 읽기: 뿌리 + (켰으면) 같은 주인의 하위를 언제순으로, 숨긴(moderation) 것은 뺀다. */
async function loadPage(token: string): Promise<PublicPage | null> {
  if (!/^[A-Za-z0-9_-]{16,40}$/.test(token)) return null;
  const db = getFirestore();
  const link = await db.collection("publicLinks").doc(token).get();
  if (!link.exists) return null;
  const blockId = String(link.get("blockId") ?? "");
  const owner = String(link.get("ownerId") ?? "");
  const rootDoc = await db.collection("blocks").doc(blockId).get();
  if (!rootDoc.exists || rootDoc.get("ownerId") !== owner) return null;
  const pl = rootDoc.get("publicLink") as { token?: string; children?: boolean } | undefined;
  if (pl?.token !== token || rootDoc.get("moderation")) return null;
  const root = recordOf(rootDoc);
  const records = new Map<string, PublicRecord>([[root.id, root]]);
  if (pl.children === true) {
    let frontier = [root];
    for (let depth = 0; depth < MAX_DEPTH && frontier.length && records.size < MAX_RECORDS; depth++) {
      const next: PublicRecord[] = [];
      for (const parent of frontier) {
        const kids = await db.collection("blocks").where("parentId", "==", parent.id).where("ownerId", "==", owner).get();
        const list = kids.docs.filter((d) => !d.get("moderation") && !records.has(d.id)).map(recordOf).sort((a, b) => a.at - b.at);
        for (const k of list) {
          if (records.size >= MAX_RECORDS) break;
          records.set(k.id, k);
          parent.childIds.push(k.id);
          next.push(k);
        }
      }
      frontier = next;
    }
  }
  // 범위 밖 링크 타이틀(같은 주인 기록만 이름을 보인다, 남의 기록은 적힌 이름만).
  const outsideIds = new Set<string>();
  for (const r of records.values()) for (const f of r.fields) {
    const k = f.type?.kind;
    if (k !== "block") continue;
    for (const ref of refsOf(f.value)) if (ref.id && !records.has(ref.id) && !ref.title) outsideIds.add(ref.id);
  }
  const outside = new Map<string, string>();
  for (const id of [...outsideIds].slice(0, 50)) {
    const d = await db.collection("blocks").doc(id).get();
    if (d.exists && d.get("ownerId") === owner && !d.get("moderation")) outside.set(id, String(d.get("title") ?? ""));
  }
  const colorsDoc = await db.collection("users").doc(owner).collection("settings").doc("keywordColors").get();
  const colors = (colorsDoc.get("colors") as Record<string, number> | undefined) ?? {};
  return { token, root, records, colors, outside };
}

/** Storage 내려받기 주소(토큰이 없으면 만든다). 서명 권한 없이 쓰는 방법. */
async function photoUrls(paths: string[]): Promise<Map<string, string>> {
  const bucket = getStorage().bucket();
  const out = new Map<string, string>();
  await Promise.all(paths.map(async (p) => {
    try {
      const file = bucket.file(p);
      const [meta] = await file.getMetadata();
      let token = String((meta.metadata as Record<string, unknown> | undefined)?.firebaseStorageDownloadTokens ?? "").split(",")[0];
      if (!token) {
        token = randomUUID();
        await file.setMetadata({ metadata: { firebaseStorageDownloadTokens: token } });
      }
      out.set(p, `https://firebasestorage.googleapis.com/v0/b/${bucket.name}/o/${encodeURIComponent(p)}?alt=media&token=${token}`);
    } catch (e) {
      logger.warn("public_photo_missing", { path: p, error: String(e) });
    }
  }));
  return out;
}

function send(res: { set: (k: string, v: string) => unknown; status: (n: number) => { send: (b: string) => unknown } }, code: number, html: string) {
  res.set("Content-Type", "text/html; charset=utf-8");
  res.set("X-Robots-Tag", "noindex, nofollow, noarchive");
  res.set("Cache-Control", code === 200 ? "private, max-age=60" : "no-store");
  res.set("Referrer-Policy", "no-referrer");
  res.status(code).send(html);
}

export const publicRecord = onRequest({ region: REGION, memory: "256MiB", maxInstances: 10 }, async (req, res) => {
  const m = /^\/r\/([^/]+)(\/report)?\/?$/.exec(req.path);
  const token = m?.[1] ?? "";
  const page = token ? await loadPage(token) : null;
  if (!page) {
    send(res, 404, messagePage("볼 수 없는 기록이에요. 공개가 꺼졌거나 지워졌을 수 있어요."));
    return;
  }
  let reported = false;
  if (m?.[2] && req.method === "POST") {
    const ip = String(req.headers["x-forwarded-for"] ?? req.ip ?? "").split(",")[0].trim();
    const who = "web_" + createHash("sha256").update(ip).digest("hex").slice(0, 16);
    if (await allowRate(who, "publicReport", [perMinute(3), perDay(20)])) {
      const body = (req.body ?? {}) as Record<string, unknown>;
      const reason = REASONS.some(([v]) => v === body.reason) ? String(body.reason) : "other";
      const note = String(body.note ?? "").trim().slice(0, 500);
      await getFirestore().collection("reports").add({
        reporterId: who,
        target: { kind: "block", id: page.root.id, ownerId: String((await getFirestore().collection("blocks").doc(page.root.id).get()).get("ownerId") ?? "") },
        reason,
        ...(note ? { note } : {}),
        createdAt: FieldValue.serverTimestamp(),
      });
    }
    reported = true;
  }
  const urls = await photoUrls([...page.records.values()].flatMap((r) => r.photos));
  send(res, 200, renderPage(page, (p) => urls.get(p) ?? "", reported));
});
