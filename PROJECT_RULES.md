# AqarPlus — قواعد الجلسات والتطوير (PROJECT RULES)

هذا الملف مؤشر مختصر في جذر المشروع وفق القسم `22.1` و`23` من المرجع الحاكم.

**مجلد الحوكمة الدائم:** `docs/project-governance/`  
**المرجع الحاكم الأساسي:** `docs/project-governance/MASTER_PROJECT_REFERENCE.md` (نسخة V4 المرجعية من `public/assets/aistudio/AqarPlus_MASTER_V4_00e76eec.md`)

---

## قواعد إلزامية قبل أي تعديل برمجي في أي جلسة لاحقة
1. اقرأ بالترتيب داخل `docs/project-governance/`:
   - `MASTER_PROJECT_REFERENCE.md`
   - `DOC_INDEX.md`
   - `NEXT_SESSION_HANDOVER.md`
   - `TESTING_STATUS.md`
   - `ISSUE_REGISTER.md`
   - `DECISIONS_OPEN.md`
   - `DEFERRED_ISSUES.md`
   - وملف المرحلة الجارية داخل `docs/project-governance/PHASES/` (آخر مرحلة: `phase-3B.md`).
2. افحص حالة المستودع/الملفات الفعلية أولاً (`git status` إن وُجد مستودع، وتحقّق من استمرار صلاحية الأدلة وعدم تغيّر الملفات بعد آخر SHA-256 موثق).
3. التزم بمستويات الأدلة **E1..E6**: لا تعلن اكتمال أي ميزة أو شاشة دون الدليل الفعلي المناسب (خصوصاً **E4** للتحقق البصري للواجهات على Android).
4. **المحظورات الثابتة:**
   - لا `connectedAndroidTest`؛ استخدم اختبارات JVM/Robolectric المعزولة فقط (`JAVA_TOOL_OPTIONS="-Duser.home=/home/appuser" gradle :app:testDebugUnitTest --no-configuration-cache`).
   - لا إخفاء أو تعديل أو تعطيل لاختبارات فاشلة خارج النطاق (تُسجّل `Known-Failing`).
   - لا تغيير على `AppDatabase` أو إنشاء Migration جديدة أو حذف جداول/سجلات قديمة دون تحليل وموافقة صريحة.
   - لا انتقال إلى مرحلة تالية ولا تنفيذ أي بند `NEEDS_DECISION` أو `DEFERRED` دون موافقة صريحة من المالك.
   - هذا المشروع يستخدم **نسخاً احتياطية يدوية بالبصمات SHA-256** في `/backups/` نظراً لعدم تهيئة Git في بيئة العمل؛ التزم بتوثيق ذلك ولا تدّعِ وجود Git commits.
