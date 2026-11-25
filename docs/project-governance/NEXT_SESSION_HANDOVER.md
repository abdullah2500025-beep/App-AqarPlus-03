# NEXT SESSION HANDOVER — AqarPlus (عقار بلس)

**آخر تحديث:** 2026-11-22 (بداية جلسة إغلاق المرحلة الفرعية 3B — الخطوة 0)  
**المرجع الحاكم:** `docs/project-governance/MASTER_PROJECT_REFERENCE.md` (V4 — مرفق في `public/assets/aistudio/AqarPlus_MASTER_V4_00e76eec.md`)  
**المرحلة الجارية:** إغلاق المرحلة الفرعية **3B** (الخطوة 0 مكتملة؛ بانتظار بدء الخطوة 1)

---

## 1. حالة Git (تم فحصها قبل أي تعديل)
- **المستودع:** غير مهيأ كـ Git repository في بيئة العمل:
  - `git status --short`: `fatal: not a git repository (or any of the parent directories): .git`
  - `git log -5 --oneline`: `fatal: not a git repository (or any of the parent directories): .git`
  - `git branch --show-current`: `fatal: not a git repository (or any of the parent directories): .git`
- لا توجد نقطة رجوع via Git؛ تم تعويض ذلك بنسخة احتياطية مستقلة مع بصمات SHA-256.

---

## 2. النسخ الاحتياطية على القرص
- **خط الأساس قبل Phase B/E/3:** `/backups/phase1_baseline_project_snapshot.tar.gz` + `/backups/phase1_baseline_manifest.json`
- **نسخة ما قبل إغلاق 3B:** `/backups/pre_3B_close/` + `/backups/pre_3B_close/SHA256SUMS.txt` (تشمل الملفات الثمانية + `LegacyScheduleReconciler.kt`).

---

## 3. نقطة التوقف الحالية والخطوات القادمة في 3B
1. **الخطوة 0 (مكتملة):** فحص Git، نسخ الملفات الثمانية إلى `/backups/pre_3B_close/` مع SHA-256، وإنشاء هذا الملف.
2. **الخطوة 1 (قادمة):** إصلاح `LegacyScheduleReconciler.kt` (`coveredSlotKeys` تُضاف فقط عند إنشاء قسط فعلي يمثل الفترة) + توسيع اختبارات المصالحة لـ v7 (4 أقساط `PENDING_REVIEW`، بقاء `RENT` و`ADVANCE` كـ `UNALLOCATED_HISTORICAL`، عدم المعاملة كإيراد/تأمين، الحفظ الحرفي للإيصالات، idempotency عند إعادة تشغيل المصالحة).
3. **الخطوة 2 (معلقة):** ربط `MainUiState` و`MainViewModel` بتدفقات v14 (`paymentSchedules`، `scheduledInstallments`، `paymentCollectionTransactions`، `PortfolioCollectionMetrics`) وعمليات التحصيل والمراجعة (`recordInstallmentCollection`، `allocateUnallocatedCollectionToInstallment`، `confirmPendingReviewInstallment`، `computePortfolioMetricsSnapshot`) مع حالات Loading/Success/Error والتحقق من الهللات وحماية الضغط المزدوج — دون تعديل أي شاشة.
4. **الخطوة 3 (معلقة):** التحقق والاختبار الشامل للنسخ الاحتياطي v8 وv7 وما قبلها (المفاتيح الأجنبية، الإيصالات، مجموع التحصيلات، Rollback، وعدم تحديث `SettingsDataStore` إلا بعد نجاح الاستعادة).
5. **الخطوة 4 (معلقة):** إنشاء/تحديث ملفات الحوكمة في `docs/project-governance/` بالأدلة E1–E6.
6. **الخطوة 5 (معلقة):** تشغيل الأمر المعتمد لاختبارات Unit/Robolectric (بما فيها `MicrosoftToDoComprehensiveAuditTest` كما هي دون تعديل) وتوثيق النتائج بأمانة.

---

## 4. المحظورات الصارمة
- لا Commit / Push / Merge / Reset.
- لا Migration جديدة ولا تعديل على `Entities.kt` أو مخطط Room v14.
- لا تعديل أي شاشة UI جديدة ولا بدء المرحلة 4 أو المرحلة 5.
- لا تعديل أو تعطيل لاختبارات أو كود Microsoft To Do (تبقى `DEFERRED`).
- لا حذف لبيانات `payments` أو `custom_schedules` القديمة.
