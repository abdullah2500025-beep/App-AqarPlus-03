---
name: Emerald Estate
colors:
  surface: '#faf8ff'
  surface-dim: '#d2d9f4'
  surface-bright: '#faf8ff'
  surface-container-lowest: '#ffffff'
  surface-container-low: '#f2f3ff'
  surface-container: '#eaedff'
  surface-container-high: '#e2e7ff'
  surface-container-highest: '#dae2fd'
  on-surface: '#131b2e'
  on-surface-variant: '#3f4942'
  inverse-surface: '#283044'
  inverse-on-surface: '#eef0ff'
  outline: '#6f7972'
  outline-variant: '#bfc9c0'
  surface-tint: '#1f6b49'
  primary: '#004a2e'
  on-primary: '#ffffff'
  primary-container: '#146342'
  on-primary-container: '#92dcb3'
  inverse-primary: '#8cd6ad'
  secondary: '#006c46'
  on-secondary: '#ffffff'
  secondary-container: '#9cf5c3'
  on-secondary-container: '#0e734b'
  tertiary: '#633300'
  on-tertiary: '#ffffff'
  tertiary-container: '#854600'
  on-tertiary-container: '#ffbf8c'
  error: '#ba1a1a'
  on-error: '#ffffff'
  error-container: '#ffdad6'
  on-error-container: '#93000a'
  primary-fixed: '#a8f3c8'
  primary-fixed-dim: '#8cd6ad'
  on-primary-fixed: '#002112'
  on-primary-fixed-variant: '#005234'
  secondary-fixed: '#9cf5c3'
  secondary-fixed-dim: '#80d8a9'
  on-secondary-fixed: '#002112'
  on-secondary-fixed-variant: '#005234'
  tertiary-fixed: '#ffdcc3'
  tertiary-fixed-dim: '#ffb77d'
  on-tertiary-fixed: '#2f1500'
  on-tertiary-fixed-variant: '#6e3900'
  background: '#faf8ff'
  on-background: '#131b2e'
  surface-variant: '#dae2fd'
typography:
  display-lg:
    fontFamily: Plus Jakarta Sans
    fontSize: 32px
    fontWeight: '800'
    lineHeight: 40px
  display-lg-mobile:
    fontFamily: Plus Jakarta Sans
    fontSize: 26px
    fontWeight: '800'
    lineHeight: 34px
  headline-lg:
    fontFamily: Plus Jakarta Sans
    fontSize: 22px
    fontWeight: '700'
    lineHeight: 30px
  headline-md:
    fontFamily: Plus Jakarta Sans
    fontSize: 18px
    fontWeight: '700'
    lineHeight: 26px
  title-md:
    fontFamily: Plus Jakarta Sans
    fontSize: 16px
    fontWeight: '600'
    lineHeight: 24px
  body-lg:
    fontFamily: Plus Jakarta Sans
    fontSize: 15px
    fontWeight: '500'
    lineHeight: 22px
  body-md:
    fontFamily: Plus Jakarta Sans
    fontSize: 14px
    fontWeight: '400'
    lineHeight: 20px
  label-md:
    fontFamily: Plus Jakarta Sans
    fontSize: 12px
    fontWeight: '600'
    lineHeight: 16px
  label-sm:
    fontFamily: Plus Jakarta Sans
    fontSize: 11px
    fontWeight: '500'
    lineHeight: 14px
rounded:
  sm: 0.25rem
  DEFAULT: 0.5rem
  md: 0.75rem
  lg: 1rem
  xl: 1.5rem
  full: 9999px
spacing:
  gutter: 1rem
  margin: 1rem
  space-xs: 0.25rem
  space-sm: 0.5rem
  space-md: 1rem
  space-lg: 1.25rem
  space-xl: 1.75rem
---

## Brand & Style

The visual identity embodies professional modern property management tailored for real estate owners, landlords, and property supervisors. The brand projects credibility, fiscal precision, and serene control. It conveys an experience that feels as dependable as an institutional banking application, yet as fluid and friendly as a modern consumer utility.

### Visual Aesthetic & Philosophy
- **Style:** Modern FinTech / Clean Executive Minimalist.
- **RTL-First Structure:** Every element is architected around native right-to-left optical weight, honoring Arabic typographic alignment, logical balance, and natural reading paths.
- **Surface Quality:** Crisp, high-clarity white modular cards seated upon a soft, tinted grey background to prevent glare and eye fatigue during prolonged operational use.
- **Emotional Intent:** Trust, solvency, effortless organization, and calm authority over rental portfolios.

## Colors

The color palette centers on prestigious deep emerald hues, conveying financial health, growth, and real estate prosperity.

### Palette Architecture
- **Primary Emerald (`#146342`):** Reserved for primary actions, floating action buttons, dominant financial overview cards, active state pills, and brand anchors.
- **Secondary Emerald (`#1B7A52`):** Utilized for interactive hover/press states, progress indicators, and subtle emerald badges.
- **Tertiary Amber (`#D97706`):** An alert and awareness accent utilized for vacancy notifications, pending collections, and caution flags without inducing anxiety.
- **Neutral Dark (`#0F172A`):** Deep navy-slate providing crisp legibility for Arabic text hierarchy, high-contrast headings, and navigational icons.
- **Neutral Surface & Background (`#F8F9FA` & `#FFFFFF`):** Background canvas utilizes `#F8F9FA` with white (`#FFFFFF`) card containers, outlined by delicate borders (`#E2E8F0`) for structural separation.

## Typography

The type system pairs modern, geometric clarity with seamless multi-script compatibility for Arabic and Latin numerals.

### Typographic Principles
- **Numeral Presentation:** Financial sums and amounts must display in bold, unambiguous weights, positioned coherently alongside currency descriptors (`SAR`).
- **Hierarchy:** Strict distinction between section headers (`headline-md`), unit titles (`title-md`), and supplementary metadata (`body-md` / `label-sm`).
- **RTL Line Heights:** Generous line heights are maintained across all levels to prevent Arabic diacritics and ascenders/descenders from clipping.

## Layout & Spacing

The layout is built for native mobile viewports with an 8pt vertical rhythm, optimizing information density for one-handed operation.

### Layout Mechanics
- **Grid Structure:** Fluid single-column stacked layout on mobile devices with `1rem` (16px) standard outer margins.
- **Card Gaps:** Vertical rhythm between modular overview cards utilizes `space-md` (16px), maintaining tight, cohesive grouping.
- **RTL Spatial Awareness:** Padding and margin declarations map to logical properties (`padding-inline-start`, `margin-inline-end`) ensuring native mirroring across layouts.

## Elevation & Depth

Visual depth is achieved through an interplay of soft ambient shadows, subtle surface outlines, and deep primary fills.

### Elevation Levels
- **Level 0 (Base Canvas):** Background color `#F8F9FA` without elevation.
- **Level 1 (Standard Cards & Inputs):** Solid white surface `#FFFFFF`, bordered by a subtle `1px solid #E2E8F0` ring and an ultra-soft ambient shadow: `box-shadow: 0 2px 8px -2px rgba(15, 23, 42, 0.05)`.
- **Level 2 (Hero Metric Cards & Drawers):** High-contrast primary green fill (`#146342`) or modal sheets with `box-shadow: 0 10px 25px -5px rgba(20, 99, 66, 0.18)`.
- **Level 3 (Floating Actions & Modals):** Central navigation action buttons utilize deep diffuse elevation: `box-shadow: 0 8px 20px -4px rgba(20, 99, 66, 0.35)`.

## Shapes

The interface embraces generous, modern curved corners that soften dense financial tables and property rosters.

### Corner Radius Standards
- **Containers & Cards:** Styled with `rounded-2xl` (16px / `1rem`) corner radiuses for an approachable, finished feel.
- **Inputs & Dropdowns:** `12px` (`0.75rem`) border radiuses providing comfortable touch targets.
- **Pills & Status Badges:** Fully rounded (`9999px`) for state indicators (e.g., "مدفوع", "معلق").
- **Floating Center Button:** True circular profile (`rounded-full`) anchoring the bottom navigation bar.

## Components

### Hero Overview Card
- **Background:** Rich primary emerald (`#146342`) with subtle tone-on-tone divider lines (`rgba(255, 255, 255, 0.15)`).
- **Typography:** White title headers with prominent display typography for net calculations.
- **Secondary Metrics:** Revenue and expense metrics aligned symmetrically with directional indicators (downward arrow for income, upward for expenses).
- **Interactive Action Strip:** Bottom interactive link with soft chevron indicators pointing left for RTL navigation.

### Metric & Status Cards
- **Structure:** Clean white rounded-2xl containers with thin border lines (`#E2E8F0`).
- **Progress Trackers:** Full-width rounded progress bars utilizing primary green for completion status against muted track fills (`#F1F5F9`).
- **Vacancy Warnings:** Warm amber outlines (`#FDE68A`) with subdued tinted icon backdrops for vacancy metrics.

### Input Fields & Selectors
- **Container:** Height of 52px for optimal thumb reachability.
- **Borders:** `1px solid #E2E8F0`, transitioning to `2px solid #146342` on active focus.
- **Icon Placement:** Embedded icons positioned logically on the inner trailing or leading edges, matching RTL conventions (leading icons on the right edge, selectors on the left).
- **Helper Labels:** Positioned above inputs in `neutral-dark` (`#0F172A`) with obligatory asterisks colored in primary green or subtle coral.

### Bottom Navigation Bar
- **Surface:** Fixed white dock with a crisp upper hairline divider (`#E2E8F0`).
- **Prominent Center Action:** Raised circular green button (`#146342`) with an overlaid plus icon for quick recording of leases, units, or payments.
- **Tab Items:** Dual-state icons with `active` state rendered in `#146342` paired with a soft rounded background pill, and `inactive` state rendered in muted slate (`#64748B`).