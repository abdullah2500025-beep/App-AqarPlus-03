# AqarPlus – SMART FORMS 2030
# سجل التطوير والتوثيق المرحلي (Changelog)

---

## المرحلة 0 (Phase A): فحص المشروع وتوثيق الوضع الحالي
- **التاريخ:** 2026-11-21
- **الحالة:** مكتملة (تم التحقق والالتزام بعدم تعديل أي شاشات إدخال أو جداول قبل اعتماد الخطة).

### 1. خط الأساس المرجعي قبل التعديل (Baseline Verification)
- **البناء الأولي:** تم التحقق من استقرار المشروع المستورد سابقاً عبر إصلاح أخطاء المترجم الثلاثة في ملفات التوافق (`ExistingImportAuditor.kt`, `MsToDoImportCoordinator.kt`, `BackupManager.kt`) ونجح `assembleDebug`.
- **حالة قاعدة البيانات المرجعية:** Room `version = 12` (`emerald_estate_db`) تضم 18 جدولاً نشطاً، مع `BackupManager` إصدار `SCHEMA_VERSION = 7`.

### 2. الملفات التي تمت مراجعتها في المرحلة صفر
- **ملفات الإعداد والهوية والبناء:**
  - `/settings.gradle.kts`, `/gradle.properties`, `/gradle/libs.versions.toml`, `/app/build.gradle.kts`
  - `/app/src/main/AndroidManifest.xml`, `/app/src/main/res/values/strings.xml`, `/metadata.json`
- **طبقة البيانات والتخزين المحلي والمزامنة:**
  - `/app/src/main/java/com/example/data/local/Entities.kt`
  - `/app/src/main/java/com/example/data/local/AppDatabase.kt`
  - `/app/src/main/java/com/example/data/local/Daos.kt`
  - `/app/src/main/java/com/example/data/local/PropertyRepository.kt`
  - `/app/src/main/java/com/example/data/local/SettingsDataStore.kt`
  - `/app/src/main/java/com/example/utils/BackupManager.kt`
- **طبقة الحالة والتنقل والمنطق المشترك:**
  - `/app/src/main/java/com/example/ui/MainViewModel.kt`
  - `/app/src/main/java/com/example/MainActivity.kt`
  - `/app/src/main/java/com/example/ui/components/CommonComponents.kt`
  - `/app/src/main/java/com/example/notifications/NotificationPlanner.kt`
- **الخطوط والألوان والتوطين والتصدير:**
  - `/app/src/main/java/com/example/ui/theme/Type.kt`
  - `/app/src/main/java/com/example/ui/theme/Theme.kt`
  - `/app/src/main/java/com/example/ui/theme/Color.kt`
  - `/app/src/main/res/font/` (`almarai.ttf`, `amiri.ttf`, `cairo.ttf`, `plus_jakarta_sans.ttf`, `readex_pro.ttf`, `tajawal.ttf`)
  - `/app/src/main/java/com/example/localization/AppStrings.kt`
  - `/app/src/main/java/com/example/localization/LocalizedEnums.kt`
  - `/app/src/main/java/com/example/utils/Formatters.kt`
  - `/app/src/main/java/com/example/utils/ReportExporter.kt`
- **جميع شاشات الواجهة ونماذج الإدخال:**
  - `DashboardScreen.kt`, `MoreScreen.kt`, `PropertiesScreen.kt`, `UnitDetailScreen.kt`, `TenantsScreen.kt`, `TenantDetailAndEviction.kt`, `FinancialsScreen.kt`, `ExpenseFormSheet.kt`, `MarketingScreen.kt`, `MarketingLeadsComponents.kt`, `ArchiveAndCollectionsScreens.kt`, `CalendarAndTemplatesScreens.kt`, `ReportsScreen.kt`, `ReceiptCustomizationCard.kt`, `CompanyAndBackupScreens.kt`, `SettingsScreen.kt`, `UserAndAboutScreens.kt`, `AuthScreen.kt`, `MsToDoImportSheet.kt`, `MsToDoPreviewAndAuditComponents.kt`
- **ملفات التوثيق والاختبارات المرجعية:**
  - `/public/assets/aistudio/Image_9_138b9df1.markdown`, `/public/assets/aistudio/Image_15_138b9df1.markdown`
  - `/public/assets/aistudio/Paste_November_21__2026_-_10_15PM_771ed2b7`
  - `/app/src/test/java/com/example/FormsInteractionRobolectricTest.kt`
  - `/app/src/test/java/com/example/ThemeContrastAndCustomizationRobolectricTest.kt`
  - `/app/src/test/java/com/example/ExportVerificationRobolectricTest.kt` (وجرد الـ 14 ملف اختبار الحالية)

### 3. الملفات التي تم إنشاؤها في هذه المرحلة
- `/SMART_FORMS_2030_IMPLEMENTATION_PLAN.md` — توثيق كامل للوضع الحالي، جرد الشاشات والنماذج والجدول، المشكلات والمخاطر، تصميم `SMART FORMS ENGINE 2030`، تصميم الإضافتين الإلزاميتين (استكمال المسودات + `SaudiRiyalFont`)، خطة Migration v12+، وخطة العمل المرحلية A–H.
- `/SMART_FORMS_2030_CHANGELOG.md` — سجل التطوير المرحلي.

### 4. الملفات التي تم تعديلها في هذه المرحلة
- **لا يوجد** — التزاماً الصارم بتعليمات المرحلة صفر بعدم تعديل أي شاشات إدخال أو قاعدة بيانات أو خطوط قبل عرض نتائج الفحص واعتماد خطة التنفيذ.

### 5. أهم الملاحظات والمخاطر المسجلة أثناء الفحص
1. **اختلاف رسم النصوص في PDF عن Compose:** `ReportExporter.kt` يرسم التقارير وسندات القبض عبر `StaticLayout` على `PdfDocument Canvas`، ما يتطلب معالجة مستقلة لـ `SaudiRiyalFont` باستخدام `SpannableStringBuilder` + `MetricAffectingSpan` متوافق مع `minSdk 24`، مع بديل آمن `"ر.س"`.
2. **توافق الاختبارات القائمة للعملة والنماذج:** اختبار `ThemeContrastAndCustomizationRobolectricTest` يعتمد على وجود `"ر.س"` في `hero_currency_badge` وعدم ظهور `"SAR"`؛ واختبار `FormsInteractionRobolectricTest` يعتمد على `testTag` محددة وتسلسل `ImeAction.Next -> Done`.
3. **غياب الحماية على مستوى الأدوار والأثر المالي:** `UserRole` غير مطبّق فعلياً على الإجراءات، والحذف/التعديل المالي الحالي مباشر دون سجل تدقيق أو قيود عكس موثقة.
4. **نص إصدار قديم في شاشة التشخيص:** `UserAndAboutScreens.kt` يطبع `Room v11` رغم أن قاعدة البيانات الفعلية `v12`.
5. **عدم وجود ملفات توثيق سابقة بالمشروع:** تم تأكيد عدم وجود ملفات changelog أو plan سابقة في جذر المشروع قبل إنشاء هذا السجل.

### 6. الأعمال المتبقية (الخطوة التالية بعد الموافقة)
- **المرحلة 1 (حماية المشروع والبيانات):** تأمين اختبارات خط الأساس + اختبار ترحيل v12 + إدراج والتحقق من ملف خط `saudi_riyal.ttf` وترخيصه، ثم البدء المتدرج بالمراحل B → E → C → D → F → G → H مع التحقق والاختبار بعد كل مرحلة.

---

## المرحلة 1 (Phase 1): حماية المشروع وقاعدة البيانات والنسخ المرجعي
- **التاريخ:** 2026-11-21
- **الحالة:** مكتملة (بانتظار اعتماد المرحلة B قبل تعديل شاشات الإدخال أو قاعدة البيانات الإنتاجية).

### 1. النسخة الاحتياطية الكاملة قبل التعديل
- **أرشيف المشروع الأساسي:** `backups/phase1_baseline_project_snapshot.tar.gz` (129 ملف مصدر وموارد وإعدادات، الحجم: 1,725,532 بايت) مع ملف بصمات SHA-256 في `backups/phase1_baseline_manifest.json` أُنشئت جميعها قبل تعديل أي ملف.
- **اختبار استعادة قاعدة البيانات v12:** تم التحقق فعلياً من النسخ الاحتياطي الثنائي لملف SQLite ومن تصدير/استعادة `BackupManager` v7 JSON على جميع الجداول الـ 18 بنجاح 100%.

### 2. فحص خط الأساس للاختبارات الـ 14 (قبل التعديلات الجديدة — بشفافية كاملة)
1. **تشغيل أولي قبل أي تعديل:** فشل `:app:compileDebugJavaWithJavac` في `BuildConfig.java` بسبب وجود `MICROSOFT_CLIENT_ID=` فارغة في `/.env.example`. تم تصحيحها إلى `MICROSOFT_CLIENT_ID=MICROSOFT_CLIENT_ID_PLACEHOLDER` (المتوافقة مع `MicrosoftOAuthManager.isPlaceholderClientId`) لفك حظر المترجم وتوثيق ذلك كعطل مسبق في خط الأساس.
2. **تشغيل ثانٍ:** فشل `:app:compileDebugUnitTestKotlin` بـ 16 خطأً مسبقاً داخل ملف واحد فقط من المستورد (`MicrosoftToDoComprehensiveAuditTest.kt`: استيراد `assertDoesNotExist` غير الصالح + معاملات قديمة لـ `PropertyEntity` و`TenantEntity` و`PaymentEntity`). لم تتأثر الـ 13 حزمة اختبارية الأخرى.
3. **تشغيل كامل الـ 14 حزمة (بعد مواءمة التوقيعات المعيبة في `MicrosoftToDoComprehensiveAuditTest.kt` فقط لتنفيذ الاختبارات دون إخفاء تأكيداتها):**
   - **إجمالي اختبارات خط الأساس:** `96` اختباراً في `14` ملفاً → **نجح `92`** وفشل **`4`** (جميعها مسبقة داخل `MicrosoftToDoComprehensiveAuditTest.kt`: `scenario 1 to 3`, `scenario 4`, `scenario 7 and 8`, و`scenario 13b` الذي يستخدم DDL قديمة لا تطابق Room v12).
   - **الـ 13 ملفاً الأخرى (`86` اختباراً):** **نجحت 100% (`86 / 86`)** دون أي فشل.

### 3. فحص وتركيب خط `SaudiRiyalFont`
- **المصدر والترخيص:** `emran-alhaddad/Saudi-Riyal-Font` بترخيص **SIL Open Font License (OFL) Version 1.1** (يسمح بالتضمين والتوزيع المجاني/التجاري دون إنترنت داخل APK وPDF مع حفظ الإشعار).
- **التحقق البنيوي والجليفي (Binary SFNT + Android Resources):**
  - `saudi_riyal.ttf` (2,916 بايت، SHA-256 `e3449bada8a339507601e76ad182ce408c20535afe768ced588b06512f705546`) و`saudi_riyal_bold.ttf` (2,876 بايت، SHA-256 `5ed1e7f9c8c76af4c4c5d22d93e5cadc4e46c58f34c7d544d29fe8fb406da3c1`).
  - ترويسة SFNT قياسية `0x00010000`، جدول `cmap` يحتوي الجليف الرسمي للريال السعودي **`U+20C1`** (`gid=8`, `numContours=2`) وجليف التوافق **`U+E900`** (`gid=11`, `numContours=2`).
- **الملفات المضافة بعد التحقق:**
  - `app/src/main/res/font/saudi_riyal.ttf`
  - `app/src/main/res/font/saudi_riyal_bold.ttf`
  - `app/src/main/assets/SAUDI_RIYAL_FONT_OFL_LICENSE.txt`

### 4. اختبارات المرحلة الأولى المضافة (`Phase1DatabaseProtectionAndMigrationTest.kt`)
- **النتيجة:** **`4 / 4` ناجحة (100%)**:
  1. زرع واستعادة نسخة احتياطية ثنائية وJSON لـ **جميع الجداول الـ 18** في Room v12.
  2. اختبار `MIGRATION_11_12` الحقيقي على مخطط v11 الأصلي مع تحقق `PRAGMA integrity_check == ok` و`foreign_key_check` فارغ.
  3. تجربة ترحيل أمامي غير هدامة (`v12 -> v13 Dry-Run`) على نسخة مزروعة بجميع الجداول الـ 18، مع التحقق من عدم فقدان أو تكرار أي صف، والتراجع المعاملاتي الآمن عند الفشل.
  4. التحقق البرمجي من تحميل `R.font.saudi_riyal` و`R.font.saudi_riyal_bold` دون إنترنت ووجود `U+20C1` وملف ترخيص OFL 1.1.
- **الإجمالي بعد المرحلة الأولى (`15` ملف اختبار):** **`100` اختبار** → **`96` ناجح** (`86` أساسي + `6` تدقيق قديم + `4` حماية المرحلة 1) و**`4` فشل مسبق موثّق فقط في `MicrosoftToDoComprehensiveAuditTest.kt`**.
- **التحقق من البناء:** نجح `compile_applet` بالكامل دون أخطاء.

---

## المرحلة B (Phase B): نواة `SMART FORMS ENGINE` + `SaudiRiyalFont` + النموذجان التجريبيان
- **التاريخ:** 2026-11-21
- **الحالة:** مكتملة (تم إيقاف التنفيذ عند بوابة الاعتماد قبل الانتقال للمراحل اللاحقة E/C/D/F/G/H، مع بقاء Room على الإصدار `12` دون أي تعديل أو ترحيل فعلي).

### 1. حماية المشروع وقاعدة البيانات
- **النسخة الاحتياطية المرجعية:** فُحصت ملفات `/backups/phase1_baseline_project_snapshot.tar.gz` (129 ملفاً، 1,725,532 بايت) و`/backups/phase1_baseline_manifest.json` وبقيت محفوظة دون تعديل مع تطابق كامل لبصمات SHA-256 (`129/129`, `mismatches=0`).
- **قاعدة البيانات الإنتاجية:** بقي `AppDatabase` على `version = 12` (18 جدولاً) دون أي تعديل على الكيانات أو `DAO` أو ترحيل فعلي.

### 2. الملفات التي تم إنشاؤها أو تعديلها في المرحلة B
- **إنشاء نواة `SMART FORMS ENGINE` (`app/src/main/java/com/example/forms/`):**
  - `FormSchema.kt` — `FormType`, `FormFieldType`, `FormOption`, `FieldRule`, `ValidationRule`, `FormFieldSchema`, `FormSectionSchema`, `FormSchema`.
  - `FormDataManager.kt` — `AttachmentKind`, `FormAttachment`, `FormDataSnapshot`, `FormDataManager`.
  - `DynamicVisibilityRules.kt` — مقيم القواعد الشرطية النقي، الحقول الظاهرة، وحساب سلسلة التركيز `ImeAction` مع تخطي الحقول المخفية.
  - `ValidationEngine.kt` — التحقق من الحقول الظاهرة فقط وإرجاع خريطة الأخطاء ومفتاح أول حقل غير صالح.
  - `AttachmentManager.kt` — `AttachmentHelper` وإدارة المرفقات عبر `PickVisualMedia` و`OpenDocument` (متوافق مع سياسة Google Play دون أذونات تخزين واسعة).
  - `SmartSelection.kt` — `SmartSelectionHelper` (بحث موحّد بالأرقام العربية واللاتينية وتطبيع الهمزات/التاء) و`SmartSelectionField` (نافذة بحث واختيار مع قفل العناصر غير المتاحة وزر `+ إضافة سريعة` مع حفظ حالة النموذج).
  - `FormEngine.kt` — `FormEngine`, `FormSessionStatus` (`DRAFT`, `IN_PROGRESS`, `COMPLETED`, `APPROVED`) وقفل الحماية من الإرسال المزدوج (`isSubmitting`).
  - `FieldComponentsLibrary.kt` — مكتبة مكونات Glass Morphism 3.0 المشتركة (`FormGlassSectionCard`, `FormHeaderBlock`, `FormValidationBanner`, `FormSwitchTile`, `FormChipsSelector`, `FormInfoBannerCard`, `FormPrimarySubmitButton`).
  - `FormRenderer.kt` — العارض الموحد التفاعلي (`rowGroupId`، سلسلة `FocusRequester`/`ImeAction`، `DatePicker`، `MoneyFieldComponent`، `SmartSelectionField`، `FormAttachmentField`، وفتحات `CUSTOM_CONTENT`).
  - `PilotFormSchemas.kt` — `ExpenseFormSchemaFactory` و`PropertyFormSchemaFactory`.
- **تحديث نظام الخطوط ومكونات العملة (`SaudiRiyalFont`):**
  - تعديل `app/src/main/java/com/example/ui/theme/Type.kt` — إضافة `SaudiRiyalFontFamily` و`SaudiRiyalFontSupport` (تحميل محلي دون إنترنت + فحص `U+20C1` و`cmap`) مع الإبقاء التام على `CairoFontFamily` و`TajawalFontFamily` و`AlmaraiFontFamily` و`ReadexProFontFamily` و`AmiriFontFamily` و`Custom`.
  - إنشاء `app/src/main/java/com/example/ui/components/CurrencyComponents.kt` — `CurrencyDisplayHelper`, `MoneyText`, `SaudiRiyalBadgePill`, `MoneyFieldComponent`, `SaudiRiyalTypefaceSpan` (متوافق مع `minSdk 24`)، و`PdfCurrencyHelper` (`StaticLayout` + بديل آمن `"ر.س"`، دون تغيير أي قيم رقمية مخزنة).
- **تشغيل النموذجين التجريبيين فقط (مع بقاء الـ 10 نماذج الأخرى دون أي تعديل):**
  - تعديل `app/src/main/java/com/example/ui/screens/ExpenseFormSheet.kt` (التجريبي #1): يعمل عبر `FormEngine` + `FormRenderer` + `ExpenseFormSchemaFactory` (`SmartSelection` متسلسل للعقار/الوحدة، `MoneyFieldComponent`، شرائح الحالة، مع الحفاظ التام على `testTag`s وتسلسل `ImeAction`).
  - تعديل `PropertyFormSheet` فقط داخل `app/src/main/java/com/example/ui/screens/PropertiesScreen.kt` (التجريبي #2، مع إبقاء `UnitFormSheet` وبقية الملف دون تغيير): يعمل عبر `FormEngine` + `FormRenderer` + `PropertyFormSchemaFactory` (التوليد التلقائي المشروط للوحدات، `MoneyFieldComponent` للإيجار الافتراضي، مرفق صورة عبر `PickVisualMedia`، واختيار لون البطاقة).
- **اختبارات المرحلة B الجديدة:**
  - إنشاء `app/src/test/java/com/example/PhaseBFormsEngineAndCurrencyTest.kt` (`7` اختبارات شاملة للنواة و`SaudiRiyalFont` و`MoneyText`/`MoneyFieldComponent` وPDF والاختيار الذكي والنموذجين التجريبيين).

### 3. نتائج الاختبارات الكاملة بعد المرحلة B (16 ملف اختبار — `107` اختبارات)
- **نجح:** **`103` اختبارات** (متخطى: `0`، أخطاء نظام: `0`):
  - `PhaseBFormsEngineAndCurrencyTest`: **`7 / 7` ناجحة (100%)**
  - `Phase1DatabaseProtectionAndMigrationTest`: **`4 / 4` ناجحة (100%)**
  - `FormsInteractionRobolectricTest`: **`13 / 13` ناجحة (100%)** (تشمل تفاعلات `ExpenseFormSheet` و`PropertyFormSheet` الحالية)
  - `PropertyUnitWorkflowRobolectricTest`: **`10 / 10` ناجحة (100%)**
  - الـ 11 ملفاً الأساسية الأخرى (`ExampleRobolectricTest`, `ExampleUnitTest`, `ExportVerificationRobolectricTest`, `LocalizationRobolectricTest`, `MarketingLeadsWorkflowRobolectricTest`, `MarketingOfferMediaSharingRobolectricTest`, `MicrosoftToDoMigrationRobolectricTest`, `NavigationAndListResetRobolectricTest`, `NotificationsSystemRobolectricTest`, `QuickAddAndBottomBarRobolectricTest`, `ThemeContrastAndCustomizationRobolectricTest`): **ناجحة 100%**
  - `MicrosoftToDoComprehensiveAuditTest`: **`6 / 10` ناجحة** و**`4 / 10` فاشلة مسبقاً** (نفس الإخفاقات الـ 4 المسجلة في خط الأساس دون تعديل أو إخفاء: `scenario 1 to 3`, `scenario 4`, `scenario 7 and 8`, `scenario 13b`).
- **فشل جديد في المرحلة B:** **`0`**.
