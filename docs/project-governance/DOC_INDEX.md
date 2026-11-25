# DOC INDEX — فهرس وثائق الحوكمة الدائمة (AqarPlus)

**آخر تحديث:** 2026-11-22  
**نقطة الحقيقة للمشروع:** الكود المصدري (`app/src/main/`) ← مخطط Room `v14` (`AppDatabase.kt`) ← نتائج الاختبارات الفعلية (`/app/build/test-results/testDebugUnitTest/`) ← ملفات الحوكمة في `docs/project-governance/`.

---

## 1. الملفات الأساسية في جذر المشروع
| الملف | الوظيفة | الحالة | مصدر الحقيقة |
|---|---|---|---|
| `PROJECT_RULES.md` | قواعد الجلسات والتطوير والمحظورات الإلزامية ومؤشر الحوكمة (القسم 23 من V4) | نشط | `MASTER_PROJECT_REFERENCE.md` (§22.1, §23) |
| `README.md` | تعليمات التشغيل المحلي ومؤشر مباشر إلى `PROJECT_RULES.md` و`docs/project-governance/` | محدّث | يدوي + مرجعية V4 |
| `SMART_FORMS_2030_IMPLEMENTATION_PLAN.md` | خطة تنفيذ SMART FORMS 2030 التاريخية (Phase 0 / A → H) | مرجع تاريخي | Phase 0/B |
| `SMART_FORMS_2030_CHANGELOG.md` | سجل التغييرات التاريخي للمراحل A و1 وB | مرجع تاريخي | مدمج في `MASTER_CHANGELOG.md` |

---

## 2. وثائق الحوكمة الدائمة (`docs/project-governance/`)
| الملف | الوظيفة | آخر تحديث | الحالة |
|---|---|---|---|
| `MASTER_PROJECT_REFERENCE.md` | المرجع الحاكم الأعلى (نسخة مطابقة لـ `public/assets/aistudio/AqarPlus_MASTER_V4_00e76eec.md`) | 2026-11-22 | مرجع ملزم (V4) |
| `DOC_INDEX.md` | هذا الفهرس: خريطة كل الوثائق ومصادر الحقيقة | 2026-11-22 | محدّث |
| `NEXT_SESSION_HANDOVER.md` | نقطة التوقف الدقيقة، الملفات المفحوصة وغير المفحوصة، حالة Git/Backups، والخطوة التالية الواحدة | 2026-11-22 | محدّث في إغلاق 3B |
| `TESTING_STATUS.md` | الحالة الفعلية لاختبارات Unit/Robolectric، أوامر التشغيل، أعداد XML، و`Known-Failing` (E2/E3/E4) | 2026-11-22 | محدّث في إغلاق 3B |
| `ISSUE_REGISTER.md` | سجل المشكلات الفعلية والمحققة (القسم 21.3 من V4) مع الخطورة، خطوات الإعادة، والحالة | 2026-11-22 | محدّث في إغلاق 3B |
| `MASTER_CHANGELOG.md` | السجل الموحد لكل مراحل المشروع وتعديلات إغلاق المرحلة 3B مع SHA-256 | 2026-11-22 | محدّث في إغلاق 3B |
| `DECISIONS_OPEN.md` | سجل القرارات المفتوحة `NEEDS_DECISION` بانتظار موافقة المالك (`DEC-001`..`DEC-010`) | 2026-11-22 | محدّث |
| `DEFERRED_ISSUES.md` | سجل البنود المؤجلة `DEFERRED` (بما فيها Microsoft To Do وOCR-001) | 2026-11-22 | محدّث |
| `PHASES/phase-3B.md` | وثيقة المرحلة 3B الكاملة (النطاق، الأدلة E1–E6، الملفات الثمانية، Rollback، Exit Criteria) | 2026-11-22 | محدّث في إغلاق 3B |

---

## 3. النسخ الاحتياطية وأدلة المراجعة (`/backups/`)
| المسار | الوظيفة |
|---|---|
| `backups/phase1_baseline_project_snapshot.tar.gz` | نسخة خط الأساس المرجعية قبل تعديلات Phase B/E/3 (129 ملفاً) |
| `backups/phase1_baseline_manifest.json` | بصمات SHA-256 لملفات خط الأساس الـ 129 |
| `backups/pre_3B_close/` | نسخ ما قبل إغلاق 3B للملفات الثمانية + `LegacyScheduleReconciler.kt` |
| `backups/pre_3B_close/SHA256SUMS.txt` | بصمات SHA-256 للنسخ المحفوظة قبل إغلاق 3B |
