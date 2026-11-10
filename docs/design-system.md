> arch 기준 (2026-11-03): 색·모양·그림자·간격은 이 문서를 따른다. **글꼴만 예외**로, 제목·타이틀은 Noto Serif KR, 본문·UI는 Noto Sans KR을 쓴다(Newsreader·Manrope에는 한글이 없음). 색 토큰은 앱의 `core/designsystem/Powder.kt`와 같다.

---
name: Powdered Minimalist Archive
colors:
  surface: '#fbf9f6'
  surface-dim: '#dbdad7'
  surface-bright: '#fbf9f6'
  surface-container-lowest: '#ffffff'
  surface-container-low: '#f5f3f0'
  surface-container: '#f0eeeb'
  surface-container-high: '#eae8e5'
  surface-container-highest: '#e4e2df'
  on-surface: '#1b1c1a'
  on-surface-variant: '#47464b'
  inverse-surface: '#30312f'
  inverse-on-surface: '#f2f0ed'
  outline: '#77767b'
  outline-variant: '#c8c5cb'
  surface-tint: '#5f5e61'
  primary: '#000000'
  on-primary: '#ffffff'
  primary-container: '#1b1b1e'
  on-primary-container: '#858387'
  inverse-primary: '#c8c5ca'
  secondary: '#4d616b'
  on-secondary: '#ffffff'
  secondary-container: '#cde3ef'
  on-secondary-container: '#516670'
  tertiary: '#000000'
  on-tertiary: '#ffffff'
  tertiary-container: '#261819'
  on-tertiary-container: '#957e80'
  error: '#ba1a1a'
  on-error: '#ffffff'
  error-container: '#ffdad6'
  on-error-container: '#93000a'
  primary-fixed: '#e4e1e6'
  primary-fixed-dim: '#c8c5ca'
  on-primary-fixed: '#1b1b1e'
  on-primary-fixed-variant: '#47464a'
  secondary-fixed: '#d0e6f2'
  secondary-fixed-dim: '#b4cad6'
  on-secondary-fixed: '#081e27'
  on-secondary-fixed-variant: '#354a53'
  tertiary-fixed: '#f7dcde'
  tertiary-fixed-dim: '#dac0c2'
  on-tertiary-fixed: '#261819'
  on-tertiary-fixed-variant: '#554244'
  background: '#fbf9f6'
  on-background: '#1b1c1a'
  surface-variant: '#e4e2df'
typography:
  display-lg:
    fontFamily: Newsreader
    fontSize: 48px
    fontWeight: '400'
    lineHeight: 56px
    letterSpacing: -0.02em
  display-lg-mobile:
    fontFamily: Newsreader
    fontSize: 34px
    fontWeight: '400'
    lineHeight: 42px
    letterSpacing: -0.015em
  headline-lg:
    fontFamily: Newsreader
    fontSize: 32px
    fontWeight: '400'
    lineHeight: 40px
    letterSpacing: -0.01em
  headline-md:
    fontFamily: Newsreader
    fontSize: 24px
    fontWeight: '400'
    lineHeight: 32px
  headline-sm:
    fontFamily: Newsreader
    fontSize: 20px
    fontWeight: '500'
    lineHeight: 28px
  title-md:
    fontFamily: Manrope
    fontSize: 16px
    fontWeight: '600'
    lineHeight: 24px
    letterSpacing: 0.01em
  body-lg:
    fontFamily: Manrope
    fontSize: 16px
    fontWeight: '400'
    lineHeight: 26px
  body-md:
    fontFamily: Manrope
    fontSize: 14px
    fontWeight: '400'
    lineHeight: 22px
  body-sm:
    fontFamily: Manrope
    fontSize: 12px
    fontWeight: '400'
    lineHeight: 18px
  label-md:
    fontFamily: Manrope
    fontSize: 12px
    fontWeight: '600'
    lineHeight: 16px
    letterSpacing: 0.05em
  label-sm:
    fontFamily: Manrope
    fontSize: 10px
    fontWeight: '600'
    lineHeight: 14px
    letterSpacing: 0.08em
rounded:
  sm: 0.25rem
  DEFAULT: 0.5rem
  md: 0.75rem
  lg: 1rem
  xl: 1.5rem
  full: 9999px
spacing:
  gutter: 1.25rem
  gutter-mobile: 0.75rem
  margin: 2.5rem
  margin-mobile: 1.25rem
  space-xs: 0.25rem
  space-sm: 0.5rem
  space-md: 1rem
  space-lg: 1.5rem
  space-xl: 2.5rem
  space-2xl: 4rem
---

## Brand & Style

This design system reflects an architectural, editorial sanctuary designed for sensory contemplation and taste archiving. Drawing directly from the quiet harmony of chalky mineral tones, warm afternoon shadows, and sculptural interior contours, it eschews digital clamor in favor of tactile serenity.

### Personality & Tone
- **Atmospheric & Tactile:** Reminiscent of heavy matte cotton rag paper, limewash walls, and gentle daylight filtered through sheer linen.
- **Understated Editorial Elegance:** Thoughtful negative space, disciplined serifs, and quiet micro-interactions that treat personal taste curation like a physical exhibition catalog.
- **Soft Geometry:** Gently curved arches, pill-shaped tags, and low-contrast borders that frame photography and saved artifacts without competition.

### Target Audience
Aesthetes, interior enthusiasts, designers, visual curators, and lifestyle collectors seeking a peaceful, deliberate space to organize references, objects of desire, literature snippets, and personal aesthetics away from algorithmic hyper-stimulation.

## Colors

The palette directly adopts the nuances of powdered pastels grounded on warm chalk neutrals, balanced by high-contrast mineral charcoal for razor-sharp typography.

### Foundations & Accents
- **Canvas / Base Ground (`#f0eeeb` — Cloud Dancer):** A warm, tinted chalk off-white that replaces harsh digital whites with an organic, calm canvas.
- **Surface Elevation (`#f8f7f5` & `#ffffff`):** Soft milk and pristine paper white used for elevated cards and modal containers.
- **Primary Typography & Structure (`#18181b` / `#27272a` — Deep Charcoal & Zinc):** Provides decisive optical contrast, lending authoritative editorial weight to titles and iconography.
- **Secondary Tone (`#cce2ee` — Ice Melt):** A pale, powdery sky blue representing structural calm, active status indicators, and subtle focus states.
- **Tertiary Tone (`#f2d7d9` — Raindrops on Roses):** A gentle petal blush for delicate highlighting, favoriting gestures, and saved states.

### Extended Powder Accent Palette (For Taste Categorization & Tags)
- **Lemon Icing (`#f8f1c8`):** Buttercream yellow for notes and ephemera.
- **Peach Dust (`#f5d8c6`):** Warm terracotta dust for tactile objects and textiles.
- **Almost Aqua (`#c8dcc8`):** Restful sage mist for botany, spaces, and architecture.
- **Orchid Tint (`#ded7e2`):** Whispering lilac for design pieces, scent, and sensory records.
- **Nimbus Cloud (`#d6d8db`):** Soft architectural concrete for ghost borders, dividers, and empty states.

## Typography

The typographical pairing reflects a print-quality editorial catalog.

- **Headline Voice (`Newsreader`):** A transitional, literary serif providing intellectual gravity and quiet luxury. Used with relaxed optical tracking and generous line heights. Italic cuts are frequently leveraged for poetic quotes, dates, and archive taxonomy headers.
- **Interface & Body Voice (`Manrope`):** A crisp, geometric humanist sans-serif. Highly readable at smaller scales, it maintains structural precision in menus, metadata, feed timestamps, and multi-line descriptive text without competing with the serif headlines.

## Layout & Spacing

The layout model emphasizes airy, gallery-inspired whitespace.

### Grid Rhythm
- **Canvas System:** Fluid modular grid utilizing 12 columns on desktop (max width: 1360px), 8 columns on tablet, and 4 columns on mobile.
- **Rhythm & Proportions:** Grid alignment draws from classical exhibition posters—broad side margins (`margin: 2.5rem`), spacious gutters (`gutter: 1.25rem`), and generous vertical block breathing room (`space-2xl: 4rem`) between distinct archive modules.
- **Asymmetric Composition:** Content cards often alternate between staggered masonry pairs and full-bleed architectural views, honoring visual rhythm over dense information packing.

## Elevation & Depth

Visual hierarchy is constructed through soft tonal layering, subtle architectural overlays, and ultra-diffused atmospheric shadows rather than heavy drop shadows.

- **Tonal Stepping:** Surfaces stack naturally without harsh boundaries. The canvas begins at `#f0eeeb` (Cloud Dancer); elevated modules transition to `#f8f7f5` or solid white `#ffffff`.
- **Ghost Outlines:** Instead of solid borders, cards and divider lines employ low-opacity hairline borders (`border: 1px solid rgba(24, 24, 27, 0.06)` or `#d6d8db`), preserving a light and airy silhouette.
- **Sunlit Ambient Shadows:** Shadows emulate diffused morning light through sheer drapes:
  - *Resting Card:* `0 4px 20px -2px rgba(24, 24, 27, 0.03)`
  - *Elevated / Floating Modal:* `0 16px 40px -8px rgba(24, 24, 27, 0.06), 0 0 1px rgba(24, 24, 27, 0.1)`
- **Glassmorphic Tinting:** Floating navigation bars and drawer backdrops use a powdered frost effect: `backdrop-filter: blur(16px); background: rgba(240, 238, 235, 0.82)`.

## Shapes

The geometric silhouette evokes modern interior arches and sculpted organic furniture.

- **Base Corner Radius (`roundedness: 2` — 0.5rem / 8px):** Applied to input fields, image thumbnails, and minor action triggers.
- **Sculpted Containers (`rounded-lg: 1rem` / `rounded-xl: 1.5rem`):** Used for large media viewports, floating sheets, and exhibition card surfaces.
- **Architectural Arch / Pill Elements:** Filter chips, avatar circles, category indicators, and primary pill buttons utilize fully rounded ends (`border-radius: 9999px`), referencing the arched doorways of modern minimalist architecture.

## Components

### Buttons
- **Primary Action:** Solid charcoal pill (`#18181b`) with crisp off-white text (`#f0eeeb`), padded generously (`padding: 0.75rem 1.75rem`). Hover transitions soften subtly into deep zinc with a micro-lift.
- **Secondary / Ghost Action:** Outlined with a delicate hairline (`rgba(24, 24, 27, 0.15)`), tinted with a transparent chalk wash on press.
- **Pastel Tonal Action:** Pill-shaped buttons backed with muted pastels (e.g., `#cce2ee` Ice Melt or `#f2d7d9` Raindrops on Roses) with charcoal typography for soft emphasis.

### Chips & Taste Tags
- Pill-shaped badges using the powdered pastel accents at low saturation or as solid tint backgrounds with dark text (`#18181b`).
- Used for mood tags (e.g., `#lemon-icing`, `#mineral-grey`, `#linen`, `#brutalist-ceramic`). Height fixed at 28px or 32px with `label-md` uppercase typography.

### Archive Cards (Feed & Collections)
- Generous padding (`space-md` to `space-lg`), subtle hairline border (`rgba(24, 24, 27, 0.06)`), and background tinted in `#ffffff` or `#f8f7f5`.
- Image frames incorporate delicate corner radii (`rounded-lg: 1rem`) with a slight 3:4 or 4:5 vertical editorial aspect ratio.
- Caption typography pairs a Newsreader italic subline with a concise Manrope timestamp.

### Input Fields & Search
- Borderless or ghost-underlined text inputs on a tinted `#f8f7f5` ground.
- Placeholder text in soft `Nimbus Cloud` tone (`rgba(24, 24, 27, 0.38)`). Focused state introduces a smooth ring in `Ice Melt` (`#cce2ee`).

### Checkboxes, Radios & Toggles
- Custom circular selection nodes that adopt `#18181b` when active, with subtle pastel rings (`#cce2ee` / `#f2d7d9`) during intermediate or hover states.

### Architectural Arch Display Modals
- Featured media and curated exhibitions open within containers crowned with graceful arch curvatures (`border-top-left-radius: 3rem`, `border-top-right-radius: 3rem`), mirroring classical colonnades.

## arch 적용 결정 (2026-11-04)

| 항목 | 결정 |
|---|---|
| 앱 바탕 | `#fbf9f6`(위 표의 background·surface). Canvas `#f0eeeb`는 앱 바탕으로 쓰기엔 어두워 쓰지 않는다. 실행 화면·앱 아이콘 바탕도 `#fbf9f6` |
| 글자·아이콘 | `#18181b`(Deep Charcoal) |
| 뜬 면 | 카드·장은 흰색 `#ffffff`. 바탕 위의 칩·빈 자리는 surface-container |
| 키워드 색 | 2026-11-10 다시 정함: **피드와 연결 화면이 같은 10색**(`KeywordPalette`). 차례: Ice Melt `#CCE2EE`, Raindrops on Roses `#F2D7D9`, Lemon Icing `#F8F1C8`, Peach Dust `#F5D8C6`, Almost Aqua `#C8DCC8`, Orchid Tint `#DED7E2`(디자인 시스템 파스텔 6) + Seafoam `#C6E6E1`, Periwinkle `#D4D9F3`, Pistachio `#DDE9C3`, Sand `#EBDFCC`(같은 밝기로 더한 4). 사용자가 새 종류에 고른 색(차례 번호)이 있으면 그 색, 없으면 키워드(`@`·앞뒤 공백 제외)의 해시 % 10. 쓰는 곳: `@키워드` 칩, 장 줄 블록 pill, 블록 머리, 연결 화면의 별·곡선·구름·핵, 종류 점. 파스텔 위 글자는 늘 `#18181b`. 색 고르기 동그라미는 흰 바탕에서 보이게 옅은 테두리 |
| Nimbus Cloud | 구분용이 아니라 외곽선·볼 수 없는 블록 같은 빈 자리 |
| 좋아요·담기 | 누른 상태는 하트 빨강 `#e5383b`, 담기 초록 `#1f8a4c`(팔레트 밖이지만 알아보기 쉬운 쪽을 택함). 누르지 않은 상태는 outline 회색 외곽선 |
| 장의 경계 | 블록이 장 안에 있으면 테두리는 장에만 긋고(고스트 외곽선), 블록은 테두리·그림자·바탕 없이 장 세로 가운데에 놓는다. 장 밖에 홀로 놓인 블록 카드는 자기 테두리를 쓴다 |
| 피드 글 사이 (2026-11-05) | 둥근 카드를 쓰지 않는다. 글 하나는 화면 너비 흰 바탕(`surfaceContainerLowest`)이고, 글 사이는 앱 바탕색(`#FBF9F6`) 띠 8dp로 나눈다. 장 캐러셀은 좌우 여백 없이 화면 끝까지, 글자 줄만 좌우 16dp |
| 블록 장 바탕 (2026-11-05) | 흰 종이 `#FFFFFF`(surface-container-lowest). 구분은 바탕색이 아니라 선: 피드(화면 끝까지)는 위아래 outline-variant `#C8C5CB` 1dp 선, 글 상세는 외곽선. 파스텔·secondary-container는 쓰지 않는다. 볼 수 없는 블록은 `surfaceContainerLow`. 사진 장은 흰 바탕 |
| 블록 머리 원작자 (2026-11-05) | 머리는 양 끝 정렬(SpaceBetween): 왼쪽 `키워드  ARCHIVE - No.012`(키워드 SemiBold onSurface, 번호 Medium onSurfaceVariant), 오른쪽 끝 `글 핸들`(2026-11-09, 전에는 `BY`)(10sp, Medium, 자간 1sp, onSurfaceVariant). 피드 글쓴이 줄은 `[프로필 사진] 핸들 · 시각`, 작성자 표시 없음 |
| 장 안 블록 여백 (2026-11-05) | 장 안 블록 카드 안쪽 여백 12dp(홀로 놓인 카드는 16dp). 키 칸 최소폭 40dp |
| 상태·포커스 | Ice Melt(secondary-container): 자료형 칩, 고른 항목 |

## 연결 화면 (2026-11-09)

명세 "우주 보기 (디자인)"을 따릅니다. 우주는 그림에만 쓰고, 화면 글자는 앱의 말을 씁니다.

| 토큰 (계획) | 쓰는 곳 |
| --- | --- |
| `graphCanvas` | 연결 화면 배경. 어두운 남색 계열. 앱 다크 모드와 별개 |
| `graphStar` | 별의 기본 빛. 키워드 색이 없을 때 |
| `graphKeyword*` | 키워드 영역(은하)과 별의 색. Extended Powder Accent Palette를 어두운 배경에서 읽히게 밝힌 값 |
| `graphEdge` | 장, 가리킴 선. 낮은 불투명도 |
| `graphNebula` | 키워드 구름과 검색 묶음의 바탕. 아주 낮은 불투명도 |
| `graphPulse` | 곡선 위 흐르는 점. 제공한 블록의 키워드 색을 밝힌 값 |
| `graphLabel` | 별 아래 타이틀 글자 |

| 규칙 | 내용 |
| --- | --- |
| 크기 | 별 지름 6~20dp. 누르는 영역은 48dp |
| 밝기 | 나중에. 1단계는 모두 같은 밝기(계획: 최근 7일 100%, 1년 넘으면 35%) |
| 움직임 | 껍질 회전(한 바퀴 40초 × n), 곡선 위 흐르는 점(3초, 제공 → 요청). 반짝임은 없음. 화면이 보일 때만, 절전·애니메이션 줄이기면 멈춤 |
| 은하와 구름 | 구름은 키워드 색의 아주 낮은 불투명도 원형 그라데이션. 껍질은 0.5dp 흐린 고리 |
| 위에 얹는 것 | 상단 바, 카드, 시트, 찾기와 보기 버튼은 밝은 테마 그대로 |
