# AqarPlus – SMART FORMS 2030
# خطة التنفيذ الشاملة والمعمارية الموحدة (Implementation Plan)

**تاريخ الإعداد:** 2026-11-21  
**الإصدار المرجعي الحالي للتطبيق:** `versionName = 1.0` (داخلياً 1.4.0 في شاشة حول التطبيق)، `namespace = com.example`، `applicationId = com.aistudio.emeraldestate.k9x4mp`  
**الحالة العامة للمشروع:** المرحلة الثانية (Phase B: نواة `SMART FORMS ENGINE` + `SaudiRiyalFont` + النموذجان التجريبيان) مكتملة — بانتظار اعتماد الانتقال للمرحلة التالية.

---

## 1. تتبع حالة المراحل (Stage Status Tracker)

| المرحلة | الاسم | الحالة | ملاحظات |
|---|---|---|---|
| **المرحلة 0 / A** | فحص المشروع وتوثيق الوضع الحالي ووضع الخطة | **مكتملة (Completed)** | تم فحص جميع ملفات Kotlin وGradle والخطوط والتقارير والاختبارات وإنشاء الخطة وسجل التطوير. |
| **المرحلة 1 (حماية البيانات)** | حماية المشروع وقاعدة البيانات والنسخ المرجعي | **مكتملة (Completed)** | تم إنشاء نسخة احتياطية كاملة قبل التعديل (`backups/phase1_baseline_project_snapshot.tar.gz`)، وتثبيت خط `saudi_riyal.ttf` بعد فحص سلامته وترخيصه و`U+20C1`، والتحقق من ترحيل v11→v12 وتجربة الترحيل v12→v13 بدون فقدان أو تكرار. |
| **المرحلة B** | البنية الموحدة (`SMART FORMS ENGINE`) + مكتبة المكونات + أساس `SaudiRiyalFont` + نموذجان تجريبيان | **مكتملة (Completed)** | نُفّذت حزمة `com.example.forms` (10 ملفات) + `CurrencyComponents.kt` + تكامل `SaudiRiyalFont` في `Type.kt` + تشغيل `ExpenseFormSheet` و`PropertyFormSheet` دون تعديل DB v12 أو بقية النماذج الـ 10؛ اجتياز `7/7` في اختبارات Phase B و`103/107` إجمالاً (الـ 4 المتبقية فشل مسبق فقط في `MicrosoftToDoComprehensiveAuditTest`). |
| **المرحلة E (نواة المسودات مبكراً أو متكاملة)** | نظام المسودات الموحد والحفظ التلقائي ووظيفة «استكمال» | **لم تبدأ (Not Started)** | ربط جميع النماذج بمحرك `DraftManager` قبل/مع ترحيل النماذج الأساسية لضمان الحفظ التلقائي منذ اللحظة الأولى. |
| **المرحلة C** | توحيد جميع شاشات الإدخال (الأساسية والمالية والإدارية الجديدة والقديمة) | **لم تبدأ (Not Started)** | ترحيل الـ 12 نموذجاً قائماً + إضافة الملاك والعقود المتعددة والصيانة والمشتريات والموردين والموظفين والرواتب والالتزامات والإيرادات الأخرى. |
| **المرحلة D** | مركز تخصيص النماذج والتصنيفات وطرق الدفع وقوالب الرسائل | **لم تبدأ (Not Started)** | قسم «مركز تخصيص النماذج» داخل «المزيد» مع الحقول المخصصة والشرطية والترتيب والحماية. |
| **المرحلة F** | نظام التراجع وإعادة التنفيذ (`Undo/Redo`) وسجل العمليات (`ActivityAuditLog`) وتطبيق الصلاحيات | **لم تبدأ (Not Started)** | تراجع حقيقي قابل للتحقق، ضوابط عدم الحذف الصامت مالياً، واستعادة آمنة وفق الأدوار. |
| **المرحلة G** | التكامل مع التقارير والبحث والتصفية و`SaudiRiyalFont` في PDF والإيصالات | **لم تبدأ (Not Started)** | ربط الحقول المخصصة والتصنيفات بالتقارير + تطبيق `SaudiRiyalFont` عبر `StaticLayout` في PDF والإيصالات + تدقيق الحسابات. |
| **المرحلة H** | الاختبار النهائي الشامل والتحقق من البناء والترحيل والاستعادة | **لم تبدأ (Not Started)** | تشغيل جميع اختبارات Robolectric والوحدة وبناء APK والتحقق الفعلي. |

---

## 2. الوضع الحالي للمشروع (Current State Audit)

### 2.1 التقنيات والإطار البرمجي الفعلي (Tech Stack)
- **اللغة ونظام البناء:** Kotlin مع Gradle Kotlin DSL (`build.gradle.kts`, `gradle/libs.versions.toml`), Android Gradle Plugin (`minSdk = 24`, `compileSdk = 36`, `targetSdk = 36`), معالج الرموز `KSP`.
- **واجهة المستخدم:** Jetpack Compose + Material Design 3 (`androidx.compose.material3`, Navigation Compose عبر `NavRoutes` النصية، `HorizontalPager`, `EmeraldFormBottomSheet` المبني على `ModalBottomSheet`).
- **الهوية البصرية:** نظام السمات في `ui/theme/` (`Color.kt`, `Theme.kt`, `Type.kt`) يدعم 4 قوالب ألوان (`EMERALD_ESTATE`, `ROYAL_NAVY`, `EXECUTIVE_GOLD`, `MODERN_PLUM`) × (الوضع الفاتح / الداكن / النظام) + ألوان النظام الديناميكية (`Dynamic Color` على Android 12+) مع خوارزمية `ensureMinContrast` لضمان تباين WCAG AA، وأسلوب Glass Morphism 3.0 في البطاقات والحاويات.
- **إدارة الحالة:** `MainViewModel` (`AndroidViewModel`) يدير `StateFlow<MainUiState>` و`MsToDoImportCoordinator` بالاعتماد على `PropertyRepository` وKotlin Coroutines / Flow.
- **التخزين المحلي وقاعدة البيانات:**
  - **Room Database (`AppDatabase.kt`)**: الإصدار الحالي `version = 12`، اسم الملف `emerald_estate_db`، يضم **18 جدولاً** مع ترحيلات يدوية من v1 إلى v12 (`MIGRATION_1_2` حتى `MIGRATION_11_12`).
  - **Preferences DataStore (`SettingsDataStore.kt`)**: يخزن `CompanySettings` (بيانات المكتب، الهوية، العملة، تنسيق التاريخ والأرقام، اللغة، الخط المختار، مسار الخط الخارجي، إعدادات PIN، اختصارات الرئيسية الـ 4، تفضيلات الإيصالات والتقارير، وتوجيه المهتمين).
  - **التخزين المحلي للملفات:** مجلدات التطبيق الخاصة `context.filesDir` (`property_images/`, `offer_media/`, `tenant_docs/`, `company_logos/`, `custom_fonts/`, `mstodo_attachments/`) ومشاركة الملفات عبر `FileProvider`.
- **التقارير والتصدير (`ReportExporter.kt`):** يولّد ملفات PDF عبر `android.graphics.pdf.PdfDocument` + `Canvas` + `StaticLayout` (التقرير المالي الشامل، ملخص العقود، سند القبض المنفرد بـ 3 قوالب)، وملفات Excel `.xlsx` حقيقية (OOXML Zip + XML مضغوط بدون مكتبات ثقيلة)، بالإضافة إلى المشاركة عبر واتساب والبريد الإلكتروني وحفظ Downloads/SAF.
- **النسخ الاحتياطي (`BackupManager.kt`):** إصدار المخطط `SCHEMA_VERSION = 7` بصيغة JSON محلية متوافقة رجعياً حتى الإصدار v1.
- **الإشعارات المحلية (`NotificationPlanner.kt` + Alarm/Work helpers):** يخطط إشعارات الدفعات، انتهاء العقود، المهام، والصيانة دون أي خوادم خارجية.
- **الاستيراد من Microsoft To Do (`migration/mstodo/`):** مستورد قراءة-فقط متكامل على 5 مراحل مع كشف التكرار ومعاينة قبل الحفظ.
- **الاختبارات الحالية (`app/src/test/java/com/example/`):** 14 ملف اختبار (Unit + Robolectric على SDK 36) تغطي النماذج الحالية، التنقل، التصدير، التوطين، التباين، تسويق المهتمين، استيراد MS To Do، والإشعارات.

### 2.2 الشاشات الموجودة ونماذج الإدخال الحالية (Existing Screens & Forms Inventory)

#### أ) خريطة الشاشات الحالية
1. **البوابة والأمان (`AuthScreen.kt`):** الإعداد الأولي (`OnboardingSetupContent`)، شاشة قفل PIN (`PinUnlockContent`)، وشاشة الترحيب/تبديل الحساب (`WelcomeBackUnlockContent`).
2. **التبويبات الخمسة الرئيسية + زر `+` السريع (`MainActivity.kt` + `CommonComponents.kt`):**
   - الرئيسية (`DashboardScreen.kt`)
   - العقارات والوحدات (`PropertiesScreen.kt` + تفاصيل الوحدة `UnitDetailScreen.kt`)
   - المالية (`FinancialsScreen.kt` — تبويب الدفعات والمصروفات)
   - التقارير والإحصائيات (`ReportsScreen.kt`)
   - المزيد (`MoreScreen.kt`) — يفتح الشاشات الفرعية: المستأجرون (`TenantsScreen.kt` + `TenantDetailAndEviction.kt`)، التسويق والمهتمون (`MarketingScreen.kt` + `MarketingLeadsComponents.kt`)، التحصيلات المتوقعة وأرشيف العقود (`ArchiveAndCollectionsScreens.kt`)، المهام والتقويم وقوالب التواصل (`CalendarAndTemplatesScreens.kt`)، المظهر واللغة والخطوط (`SettingsScreen.kt`)، ملف الشركة وتخصيص الإيصالات (`CompanyAndBackupScreens.kt` + `ReceiptCustomizationCard.kt`)، النسخ الاحتياطي والاستعادة (`BackupScreen`)، المستخدمون وحول التطبيق والدعم (`UserAndAboutScreens.kt`)، واستيراد Microsoft To Do (`MsToDoImportSheet.kt` + `MsToDoPreviewAndAuditComponents.kt`).

#### ب) جرد جميع نماذج الإدخال الحالية (12 سطح إدخال منفصل)
1. **`PropertyFormSheet` (`PropertiesScreen.kt`):** اسم العقار*، الموقع، نوع العقار (`PropertyType` بـ 4 قيم فقط)، عدد الأدوار، عدد الوحدات، توليد الوحدات التلقائي + الإيجار الافتراضي ودورة الدفع، صورة واحدة (`PickVisualMedia`)، لون البطاقة.
2. **`UnitFormSheet` (`PropertiesScreen.kt`):** رقم الوحدة*، الدور، الحالة (`UnitStatus`)، أساس الإيجار (`RentBasis`)، قيمة الإيجار، ملاحظات. *(ملاحظة: لا يوجد نوع للوحدة منفصل عن نوع العقار، ولا يوجد مساحة/غرف/عدادات/صور/مرفقات).*
3. **`TenantFormSheet` (`TenantsScreen.kt`):** يخلط بين **بيانات الشخص** (الاسم، الجوال الأساسي، الجوال الإضافي، رقم الهوية، تاريخ الميلاد، صورة الهوية) و**بيانات عقد لوحدة واحدة** (رقم عقد إيجار، اختيار وحدة واحدة، تواريخ العقد، شمولية الكهرباء/الماء/المكيف وأرقام العدادات، قيمة الإيجار، دورة السداد + جدول دفعات مخصص، رسوم السعي والإلغاء والتأمين، ملف العقد، ملاحظات).
4. **`PaymentFormSheet` (`FinancialsScreen.kt`):** اختيار مستأجر أو إدخال اسم يدوي، الفئة (`PaymentCategory`)، العقار/الوحدة، المبلغ*، الحالة (`PaymentStatus`)، طريقة الدفع (`PaymentMethod` بـ 4 قيم ثابتة: `BANK_TRANSFER`, `MADA`, `CASH`, `CHEQUE`)، تاريخ الاستحقاق، ملاحظات. *(إنشاء جديد فقط، بلا تعديل أو حقول ديناميكية حسب طريقة الدفع أو مرفق سند).*
5. **`ExpenseFormSheet` (`ExpenseFormSheet.kt`):** العقار، الوحدة، الفئة (`ExpenseCategory` بـ 5 قيم ثابتة فقط)، عنوان المصروف*، المبلغ*، اسم المورد كـ نص حر (`vendorName`) دون كيان موردين، التاريخ، الحالة (`PAID`/`PENDING`)، ملاحظات.
6. **`MarketingOfferFormSheet` (`MarketingScreen.kt`):** الوحدة المعروضة، عنوان العرض*، الإيجار المطلوب، وسائط متعددة مرتبة (صور/فيديو)، نص الرسالة.
7. **`MarketingLeadFormSheet` (`MarketingLeadsComponents.kt`):** الوحدة المطلوبة، العقار، الاسم*، الجوال الأساسي*، الجوال الإضافي، رقم الهوية، صورة الهوية، كشف التكرار الحي، تاريخ الميلاد، الحالة، الإيجار المقترح، السعي، دورة السداد، التأمين، رسوم الإلغاء المبكر، ملاحظات.
8. **`NewLeadSubmissionTab` (`MarketingScreen.kt`):** نموذج تسجيل مهتم مدمج داخل تبويب التسويق مكرّر للحقول مع دعم اختيار وحدات متعددة وحفظ أو إرسال واتساب أو اعتماد مباشر.
9. **`ApproveLeadBottomSheet` (`MarketingLeadsComponents.kt`):** اعتماد المهتم وتحويله لمستأجر مع اختيار وحدة شاغرة، التواريخ، القيم المالية، وكشف التكرار مع قفل `LeadStatus.APPROVED`.
10. **`TaskFormSheet` (`CalendarAndTemplatesScreens.kt`):** العنوان*، الفئة (`TaskCategory`)، التاريخ والوقت، الملاحظات، ومفتاح مزامنة تقويم الجهاز. *(لا يدعم التعديل أو الربط بعقار/وحدة/موظف/مرفقات).*
11. **`TemplateFormSheet` (`CalendarAndTemplatesScreens.kt`):** عنوان القالب*، الفئة (`TemplateCategory`)، ونص الرسالة فقط دون تحقق من صحة المتغيرات ودون نسخة عربية مستقلة عن الإنجليزية في السجل الواحد.
12. **`UserAccountFormSheet` (`UserAndAboutScreens.kt`):** الاسم*، الجوال*، البريد، الدور (`UserRole`)، ورمز PIN اختياري. *(الأدوار موجودة بالبيانات ولكن غير مفعّلة في ضبط صلاحيات الشاشات أو الإجراءات).*
13. **نماذج الإعدادات الدائمة:** `CompanyInfoScreen`، `ReceiptAndReportCustomizationCard`، `SettingsScreen`، `OnboardingSetupContent`.

### 2.3 المكونات المشتركة الحالية (`CommonComponents.kt`)
- موجود حالياً: `EmeraldTopBar`, `EmeraldBottomBar` (مع زر `+` المركزي)، `EmeraldFormBottomSheet`, `EmeraldTextField` (بصياغة موحدة مع دعم `FocusRequester` و`ImeAction` و`testTag`)، `EmeraldDropdownSelector` (بسيط عبر `DropdownMenu` بدون بحث)، `DatePickerField` و`OptionalDatePickerField` و`EmeraldDatePickerDialog`، `QuickAddActionSheet`، `ExportedFileActionSheet`، `PaymentStatusPill`، `StatusPill`، `PropertyAvatar`، `EmptyStateCard`، `ResetOnRouteLeaveEffect`.
- **ما ينقص في المكونات المشتركة:** حقول المبالغ المالية المزوّدة برمز العملة المنسق (`SaudiRiyalFont`)، البحث والاختيار الذكي (`SmartSelector` مع زر `+` لإنشاء سجل مرتبط دون فقدان النموذج)، مدير المرفقات الموحد (`AttachmentPickerAndPreview`)، إضافة العناصر المتعددة الديناميكية (`RepeatableGroupField` مثل أرقام الهواتف، الأصناف، أطراف العقد)، شريط مراحل النموذج وتلخيص المراجعة (`FormSectionStepper` + `FormReviewSummaryCard`)، شريط المسودة والتراجع، ورسائل الخطأ المتصلة بالتمرير التلقائي لأول حقل غير صالح.

### 2.4 الجداول والعلاقات الحالية في قاعدة البيانات (Room v12)
يضم `AppDatabase` (إصدار 12) الـ 18 جدولاً التالية:
1. `properties` (`PropertyEntity`) — العقارات (تملك علاقة 1:N مع `units`).
2. `units` (`UnitEntity`) — الوحدات (FK: `propertyId`).
3. `tenants` (`TenantEntity`) — يجمع بيانات المستأجر الشخصية مع بيانات العقد للوحدة الواحدة (`unitId`, `propertyId`, `rentAmount`, `leaseStartMillis`, `leaseEndMillis`, العدادات والمستندات).
4. `tenant_custom_schedules` (`TenantCustomScheduleEntity`) — دفعات الجدولة المخصصة (FK: `tenantId`).
5. `payments` (`PaymentEntity`) — الدفعات والسندات (`tenantId`, `unitId`, `propertyId`, `receiptNumber`, `amount`, `status`, `paymentMethod`, `category`).
6. `expenses` (`ExpenseEntity`) — المصروفات والصيانة مدمجة في جدول واحد (`propertyId`, `unitId`, `category`, `vendorName` كنص فقط).
7. `task_events` (`TaskEventEntity`) — المهام والتنبيهات (غير مرتبطة بعقار/وحدة/شخص).
8. `communication_templates` (`CommunicationTemplateEntity`) — قوالب التواصل (بـ حقل `body` واحد).
9. `user_accounts` (`UserAccountEntity`) — حسابات المستخدمين (`role`, `pinCode`, `isCurrent`).
10. `marketing_offers` (`MarketingOfferEntity`) — عروض التسويق (FK: `unitId`, `propertyId`).
11. `marketing_leads` (`MarketingLeadEntity`) — المهتمون مع حالة اعتماد (`APPROVED`) وربط التحويل (`convertedTenantId`).
12. `offer_templates` (`OfferTemplateEntity`) — قوالب نصوص العروض.
13. `ms_todo_sync_metadata` (`MsToDoSyncMetadataEntity`) — تتبع المزامنة مع Microsoft To Do.
14. `ms_todo_import_batches` (`MsToDoImportBatchEntity`) — دفعات الاستيراد القابلة للاستئناف.
15. `person_unit_roles` (`PersonUnitRoleEntity`) — جدول وسطي للأشخاص والوحدات والأدوار (`TENANT`, `CO_TENANT`, `PAYER`, `RESIDENT`, `OWNER`, `AGENT`, `GUARD`, `OTHER`)؛ **مستخدم حالياً بشكل رئيسي في استيراد MS To Do وغير مفعّل في شاشة إنشاء المستأجرين/العقود**.
16. `lease_groups` (`LeaseGroupEntity`) — مجموعات الإيجار المتعددة (مستوردة من MS To Do).
17. `lease_group_units` (`LeaseGroupUnitEntity`) — ربط مجموعات الإيجار بالوحدات.
18. `imported_attachments` (`ImportedAttachmentEntity`) — مرفقات مستوردة من MS To Do.

---

## 3. المشكلات والفجوات المكتشفة والمخاطر التقنية (Gaps & Risks)

1. **تشتت منطق الإدخال:** كل شاشة (`PropertyFormSheet`, `TenantFormSheet`, `PaymentFormSheet`, `ExpenseFormSheet`, ... إلخ) تعيد كتابة حالة الحقول، التحقق، التمرير، التركيز، والتعامل مع URI المرفقات بشكل مستقل.
2. **خلط الكيانات في نموذج المستأجر والوحدات:**
   - نموذج العقار يفتقر إلى **صفة العقار** (`ملك / مستأجر طويل الأمد / إدارة للغير`) وحقولها الشرطية، ولا يربط المالك بكيان مخصص (`Owner`).
   - لا يوجد فصل بين **نوع العقار** و**نوع الوحدة** (الوحدات حالياً لا تملك نوعاً أو مساحة أو غرفاً أو مرفقات مستقلة).
   - نموذج المستأجر يكرّر بيانات الشخص عند ربطه بوحدة جديدة أو عندما يكون الساكن غير المسؤول عن السداد، ولا يدعم الشركة/المؤسسة وسجلها التجاري وممثليها بشكل هيكلي، كما يخلط بين علاقة الشخص بالوحدة ووجود عقد إيجار رسمي.
3. **الغياب الكامل لكيانات مطلوبة في المواصفات:**
   - لا يوجد جدول/نموذج مستقل لـ: **الملاك**، **الموردين**، **العقود الموحدة المتعددة الوحدات/الأطراف**، **أوامر الصيانة** (منفصلة عن المصروفات لمنع الازدواج الحسابي)، **المشتريات وبنود الفواتير**، **التزامات العقار**، **الإيرادات خارج الإيجار**، و**الموظفين والرواتب**.
4. **جمود التصنيفات وطرق الدفع:**
   - فئات المصروفات وطرق الدفع محصورة في `enum` ثابت؛ المطلوب أن تكون قابلة للإدارة من **مركز التخصيص** باستخدام **معرفات ثابتة (IDs)** دون حذف تاريخي ودون الاعتماد على النص العربي كمفتاح ربط، مع الحفاظ على طرق الدفع الافتراضية الخمس المطلوبة (`تحويل بنكي، كليك، شيك، إي فواتيركم، نقداً`) وفئات المصروفات والالتزامات والدخل خارج الإيجار وأنواع العقارات والوحدات المحددة بدقة في المواصفات.
5. **غياب نظام المسودات الموحد («استكمال»):**
   - إذا خرج المستخدم من أي نموذج أو أغلق التطبيق، تضيع بيانات الإدخال الحالية تماماً. لا يوجد `DraftManager` ولا جدول مسودات ولا شاشة مسودات ولا حالات (`مسودة`، `قيد الاستكمال`، `مكتمل`، `معتمد`) ولا منع لتكرار الاعتماد.
6. **غياب نظام التراجع (`Undo/Redo`) وسجل العمليات (`ActivityAuditLog`):**
   - حالياً أي تعديل أو حذف ينفذ فوراً في Room دون لقطة قبل/بعد (`beforeJson`/`afterJson`) ودون سجل تدقيق مستقل. **خطر مالي:** السماح بالحذف الصامت للدفعات أو الإيصالات يكسر الأرصدة والتسلسل التاريخي؛ يجب اعتماد **قيد عكس/إلغاء موثق** بدلاً من الحذف الصامت للسجلات المالية المعتمدة.
7. **عدم تفعيل صلاحيات الأدوار (`RBAC`):**
   - `UserRole` (`OWNER`, `MANAGER`, `ACCOUNTANT`, `STAFF`) مخزن فقط ولا يقيّد أي عملية حذف أو تعديل مالي أو تخصيص نماذج.
8. **خطأ معلومة محلي في شاشة التشخيص:**
   - السطر `853` و`882` في `UserAndAboutScreens.kt` يعرضان `"Room v11"` نصياً رغم أن `AppDatabase.kt` في الإصدار `12`.
9. **فجوة نظام الخطوط وعرض رمز الريال السعودي (`SaudiRiyalFont`) في Compose مقابل PDF:**
   - نظام `Type.kt` / `Theme.kt` يطبّق `FontFamily` موحداً على كل النصوص.
   - `ReportExporter.kt` لا يستخدم Compose إطلاقاً؛ بل يبني `StaticLayout` على `PdfDocument Canvas` باستخدام `TextPaint` و`Typeface` محلول عبر `ResourcesCompat.getFont` أو `Typeface.createFromFile` للخط المخصص.
   - تطبيق الخط على Compose لن يظهر في PDF أو الإيصالات المطبوعة ما لم نستخدم `SpannableStringBuilder` مع `MetricAffectingSpan` مخصص (متوافق مع `minSdk 24`) يبدّل الـ `Typeface` لرمز الريال السعودي **فقط** داخل `StaticLayout`.
10. **توافق الاختبارات القائمة (`testTag`s + Semantics):**
    - اختبارات `FormsInteractionRobolectricTest`, `ExportVerificationRobolectricTest`, و`ThemeContrastAndCustomizationRobolectricTest` تتحقق من `testTag` محددة ومن تسلسل `ImeAction.Next -> Done` ومن وجود `"ر.س"` في شارة العملة (`hero_currency_badge`) وعدم ظهور `"SAR"`. يجب الحفاظ على جميع هذه السلوكيات وتحديث أي اختبار يمس رمز العملة بشفافية وموثوقية.

---

## 4. تصميم النظام الموحد: `SMART FORMS ENGINE 2030`

### 4.1 فصل المسؤوليات والمكونات الأساسية
سيتم بناء حزمة متخصصة داخل `com.example.forms/` (مع ربطها بـ `data/local` و`ui/components` و`ui/MainViewModel`) تفصل بوضوح بين تعريف النموذج وبياناته وعرضه والتحقق منه:

1. **`FormSchemaManager` (تعريف النماذج والحقول):**
   - سجل مركزي (`FormType` ثابتة: `PROPERTY`, `UNIT`, `PERSON_COMPANY`, `TENANT_LINK`, `LEAD`, `CONTRACT`, `PAYMENT`, `RECEIPT`, `MAINTENANCE`, `EXPENSE`, `PURCHASE`, `SUPPLIER`, `EMPLOYEE`, `PAYROLL`, `TASK`, `OBLIGATION`, `OTHER_INCOME`, `MARKETING_OFFER`, `MESSAGE_TEMPLATE`).
   - يدمج التعريف الأساسي المحمي (`isCoreProtected = true`) مع تخصيصات المستخدم المحفوظة في قاعدة البيانات (`FormConfigEntity` و`CustomFieldDefinitionEntity`) من ترتيب وظهور وإلزامية وحقول مخصصة.
   - **دليل إضافة نموذج مستقبلي:** سيتم توثيق إضافة أي نموذج جديد بخطوات قياسية (1- تسجيل `FormType` وتعريف الحقول في `DefaultFormSchemas`، 2- ربط `FormSubmissionHandler`، 3- عرضه تلقائياً عبر `UnifiedFormHost`) وتقديم مثال عملي كامل في الكود (نموذج المورد أو الالتزامات).
2. **`FormEngine` (محرك الحالة والتدفق):**
   - يدير دورة حياة الجلسة الواحدة: (`CREATE`, `EDIT`, `VIEW`, `RESUME_DRAFT`, `PREVIEW_SUBMIT`).
   - يربط البيانات الحية مع القيم الافتراضية، قواعد الظهور الشرطية، الحسابات التلقائية (مثل إجماليات المشتريات أو الضريبة أو المتبقي)، الحفظ التلقائي للمسودة، والحماية من النقر المزدوج (`isSubmitting` mutex lock).
3. **`DynamicVisibilityRules`:**
   - مقيّم قواعد شرطية نقي (Pure Engine) يدعم الشروط المركبة (`EQUALS`, `NOT_EQUALS`, `IN`, `NOT_EMPTY`, `GREATER_THAN`) — مثل إظهار حقول المالك/الإدارة حسب صفة العقار، إظهار السجل التجاري والممثلين عند اختيار «شركة»، إظهار رقم الشيك/البنك عند اختيار «شيك»، وإخفاء الحقول غير المرتبطة مع عدم إجبار المستخدم على تعبئة أي حقل مخفي.
4. **`ValidationEngine`:**
   - يتحقق من الحقول الإلزامية الظاهرة فقط، الصيغ (الجوال، الهوية، البريد، الأرقام الموجبة، تواريخ البداية ≤ النهاية)، ومنع التكرار، ويرجع `ValidationResult` تتضمن خريطة أخطاء مرتبطة بـ `fieldKey` و**مفتاح أول حقل خاطئ** للتمرير والتركيز التلقائي إليه.
5. **`FieldComponentsLibrary` (مكتبة المكونات المشتركة الـ 20+):**
   - توحّد المظهر بـ Glass Morphism 3.0 والهوية الحالية مع دعم `RTL`/`LTR`، العربية/الإنجليزية، `FocusRequester` (`Next -> Done`)، و`testTag`:
     - نصوص قصيرة وطويلة (`TextFieldComponent`)
     - أرقام ومبالغ مالية (`MoneyFieldComponent` مع دعم عرض رمز `SaudiRiyalFont`)
     - تواريخ وتاريخ ووقت (`DateFieldComponent` / `DateTimeFieldComponent`)
     - هاتف وبريد (`PhoneFieldComponent`, `EmailFieldComponent`)
     - بحث واختيار ذكي (`SmartEntitySelectorComponent` — يدعم البحث بالاسم/الرقم/المعرف، عرض الحالة ومنع اختيار سجل غير متاح مثل وحدة قيد الصيانة، وزر `+ إضافة سريعة` يرجع بالناتج تلقائياً دون فقدان النموذج الحالي)
     - قائمة منسدلة واختيار مفرد/متعدد ومفاتيح نعم/لا (`DropdownField`, `RadioChipsField`, `MultiSelectChipsField`, `BooleanSwitchField`)
     - مجموعات متعددة بـ `(+)` (`RepeatableGroupField`: أرقام هواتف متعددة، ممثلو شركة، بنود مشتريات، قطع غيار، وحدات متعددة في عقد، أطراف أدوار)
     - رفع ومعاينة الصور والمستندات (`AttachmentsFieldComponent`)
     - بطاقة المراجعة والملخص ومؤشر المراحل (`FormReviewCard`, `FormStepIndicator`, `FieldErrorBanner`, `SaveStatusBadge`).
6. **`FormRenderer`:**
   - يرسم أقسام النموذج المتسلسلة أو المرحلية (Stepper / Accordion Sections) تلقائياً من `FormSchema` + `FormState`، ويعرض الحقول المخصصة في موضعها المحدد دون الحاجة لبناء واجهة مستقلة لكل نموذج، مع دعم الهواتف الصغيرة والأجهزة اللوحية (`Compact` / `Medium` / `Expanded`).
7. **`FormDataManager` و`FormSubmissionManager`:**
   - تحويل آمن ثنائي الاتجاه بين `Entity` + `CustomFieldValues` و`FormStateSnapshot`، وتنفيذ الحفظ النهائي داخل معاملة Room ذرية (`db.withTransaction`) مع تحديث الكيانات المرتبطة وإصدار قيود التحقق النهائية.
8. **`AttachmentManager`:**
   - إدارة موحدة للصور والمستندات داخل `filesDir/attachments/` عبر Android Photo Picker (`PickVisualMedia`) و`OpenDocument` (متوافق 100% مع سياسات Google Play بدون صلاحيات تخزين واسعة).
   - يدعم ربط المرفقات بالمسودة (`ownerType = "DRAFT"`), ثم **نقل الملكية الذري** إلى السجل المعتمد (`ownerType = "PAYMENT"` إلخ) عند الاعتماد، مع تنظيف الملفات اليتيمة بأمان فقط عند تأكد عدم ارتباطها بأي مسودة أو سجل أو أرشيف تاريخي.
9. **`DraftManager` (الإضافة الإلزامية الأولى — انظر القسم 5).**
10. **`UndoRedoManager` و`ActivityAuditManager`:**
    - سجل تدقيق مستقل (`activity_audit_logs`) يحفظ لقطات JSON قبل/بعد (`beforeSnapshotJson`, `afterSnapshotJson`)، نوع العملية، المستخدم المنفذ، السبب، وإمكانية التراجع/الإعادة (`undoStack`/`redoStack`) بعد فحص تعارض العلاقات وسلامة القيود المالية (استخدام عكس/إلغاء موثق للدفعات والإيصالات المعتمدة).
11. **`CustomizationManager` و`LocalizationManager`:**
    - إدارة مركز التخصيص (الحقول، التصنيفات الثابتة المعرفات، طرق الدفع بحقولها الفرعية، قوالب الرسائل العربية/الإنجليزية المنفصلة وفحص متغيراتها) مع فصل مفاتيح البيانات عن النصوص المعروضة.

---

## 5. تصميم الإضافة الإلزامية الأولى: نظام استكمال النماذج والمسودات الموحد («استكمال»)

### 5.1 نموذج البيانات وحالات المسودة
سيُنشأ جدول `form_drafts` (`FormDraftEntity`) مرتبط بـ `AttachmentEntity`:
- **`draftId`** (`String` UUID أو `Long` AutoGenerate ثابت مع `draftUuid` للاستمرارية).
- **`formType`** (`String`): نوع النموذج (`PROPERTY`, `TENANT_LINK`, `CONTRACT`, `PAYMENT`, ...).
- **`targetRecordId`** (`Long?`): معرف السجل الأصلي عند التعديل (أو `null` للإنشاء الجديد).
- **`status`** (`DraftStatus` enum):
  1. `DRAFT` (**مسودة**): تم الحفظ الأولي أو التلقائي ولم يبدأ استكماله مجدداً بعد.
  2. `RESUMING` (**قيد الاستكمال**): فُتحت المسودة عبر زر «استكمال» ويجري تعديلها/استكمالها الآن.
  3. `COMPLETED` (**مكتمل**): اكتملت جميع الحقول الإلزامية واجتازت التحقق وجاهزة للمراجعة/الاعتماد.
  4. `APPROVED` (**معتمد**): حُوّلت نهائياً إلى سجل فعلي لمرة واحدة، أُزيلت من قائمة المسودات النشطة مع بقاء أثرها في `activity_audit_logs` (ويمكن الاحتفاظ بالسجل المرجعي مؤرشفاً مع `convertedEntityId` و`approvedAtMillis` لمنع إعادة الاعتماد).
- **`displayTitle` & `summarySubtitle`**: عنوان وصفي تلقائي (مثل اسم العقار/المستأجر/قيمة السند) للعرض والبحث.
- **`payloadJson`**: كامل بيانات الحقول القياسية + الاختيارات + المجموعات المتعددة.
- **`customFieldsJson`**: قيم الحقول المخصصة (`fieldKey -> value`).
- **`relationsJson`**: الروابط المختارة (عقار، وحدات متعددة، أشخاص وأدوار، مورد، عقد).
- **`attachmentIdsJson`**: معرفات المرفقات المرتبطة بهذه المسودة.
- **`currentSectionIndex` & `lastFocusedFieldKey`**: لاستئناف المستخدم من أقرب قسم/موضع توقف عنده.
- **`schemaVersion`**, **`createdAtMillis`**, **`updatedAtMillis`**, **`createdByUserId`**.

### 5.2 قواعد العمل الإلزامية لمسار «استكمال»
1. **ظهور المسودات:** عند الحفظ كمسودة (يدوياً أو تلقائياً عند توفر حد أدنى من الإدخال)، يظهر السجل فوراً في قائمة المسودات النشطة (`DRAFT`, `RESUMING`, `COMPLETED`) مع شارة واضحة («مسودة وليست سجلاً معتمداً») وزر بارز باسم **«استكمال» (`Resume`)**.
2. **استعادة مطابقة للأصل:** الضغط على «استكمال» يفتح `UnifiedFormSheet`/`Screen` بنفس `draftId`، محوّلاً الحالة إلى `RESUMING` (أو محافظاً على `COMPLETED` إذا كانت مكتملة)، ويستعيد: جميع الحقول، التصنيفات، الاختيارات المفردة/المتعددة، المرفقات، العلاقات المرتبطة، **الحقول المخصصة**، و**حالة الحقول الشرطية**.
3. **الحفظ التلقائي المستمر والتحديث في نفس السجل:**
   - كل تغيير حقل أو مرفق أثناء الإنشاء أو أثناء «استكمال» يُجدول حفظاً تلقائياً محلياً (debounce ~600ms + حفظ فوري عند تبديل القسم أو إغلاق النافذة أو إيقاف النشاط `onStop`).
   - التحديث يتم دائماً على **نفس السجل الأصلي** (`UPDATE form_drafts WHERE id = :draftId`)؛ يُمنع إنشاء صف جديد أو تكرار المسودة عند الخروج والعودة مرات متعددة.
4. **حماية القيم المالية والتقارير:** تُستثنى المسودات كلياً من أي استعلام حسابي (التحصيلات، المصروفات، الإيرادات، الأرصدة، السندات المعتمدة، الإشعارات المالية، أو PDF/Excel).
5. **الاعتماد النهائي والتحقق الصارم:**
   - عند ضغط «اعتماد» (من النموذج أو أثناء الاستكمال)، يُشغّل `ValidationEngine` بالكامل. إذا نقص أي حقل إلزامي أو وُجد خطأ تحقق: **يُمنع الاعتماد**، وتُبرز جميع الحقول الناقصة بقائمة خطأ واضحة وبجانب كل حقل مع التمرير التلقائي لأول حقل ناقص.
   - عند النجاح: تُنفذ معاملة ذرية (`withTransaction`) تقوم مرة واحدة فقط (مع قفل فحص `status != APPROVED`) بإنشاء/تحديث السجل التشغيلي + نقل المرفقات + حفظ الحقول المخصصة + تسجيل الحدث في `ActivityAuditLog` + وسم المسودة كـ `APPROVED` وإزالتها من قائمة المسودات النشطة.
6. **التنبيه عند التكرار:** إذا بدأ المستخدم إدخالاً يطابق مسودة نشطة سابقة (بنفس `formType` + `targetRecordId` أو نفس رقم الجوال/الهوية/رقم الوحدة)، يظهر تنبيه يقترح **«استكمال المسودة الموجودة»** أو المتابعة بوعي.
7. **اختبارات الاستمرارية بعد الإغلاق:** سيتم بناء اختبارات Robolectric/Room تغطي إغلاق `ViewModel` وإعادة فتح مثيل قاعدة البيانات (`Room.databaseBuilder` جديد على نفس المسار) للتحقق من بقاء المسودة واستكمالها واعتمادها لمرة واحدة فقط.

---

## 6. تصميم الإضافة الإلزامية الثانية: دعم خط `SaudiRiyalFont` دون المساس بخطوط التطبيق

### 6.1 نتائج فحص نظام الخطوط والتقارير الحالي
- **`Type.kt` و`Theme.kt`:** يعتمدان على `AppFontOption` (`CAIRO`, `TAJAWAL`, `ALMARAI`, `READEX_PRO`, `AMIRI`, `SYSTEM`, `CUSTOM`)، ويبنيان `Typography` كاملة موحدة لجميع النصوص، تُمرر إلى `MaterialTheme` وتُقرأ عبر `AppColors` / `MaterialTheme.typography`.
- **`SettingsScreen.kt`:** يتيح للمستخدم اختيار الخط المدمج أو استيراد ملف `.ttf/.otf` مخصص إلى `filesDir/custom_fonts/` وإزالته، واختيار العملة (`AvailableCurrencies` حيث `SAR` رمزها الافتراضي `"ر.س"`).
- **`Formatters.kt`:** يحتوي حالياً على دالة `formatAmount(amount, currencySymbol)` التي تعيد `String` مسطّحاً مثل `"3,500 ر.س"` أو `"٣٬٥٠٠ ر.س"`.
- **`ReportExporter.kt`:**
  - يبني PDF والايصالات عبر `PdfDocument` + `StaticLayout.Builder` + `TextPaint` + `resolveReportFonts()` (لا يستعمل Compose نهائياً).
  - السطر 135 يستخدم `StaticLayout.Builder.obtain(safeText, 0, safeText.length, paint, safeWidth)` — حيث `StaticLayout` يدعم `CharSequence` (`SpannableStringBuilder`) تماماً مثل `String`!
  - يولّد أيضاً Excel `.xlsx` حيث يجب أن تبقى القيم الرقمية أرقاماً خاماً داخل `<v>` مع نص نظيف للعملة.
- **ملاحظة حرجة متعلقة بالاختبارات الحالية:** `ThemeContrastAndCustomizationRobolectricTest` يختبر وجود نص `"ر.س"` في `hero_currency_badge` وعدم وجود `"SAR"`. لذلك يجب الانتباه لتمثيل رمز الريال في شجرة الدلالات (`Semantics` / `contentDescription` أو تكييف الاختبار بعد التأكد من المحرف الفعلي للخط).

### 6.2 مواصفات دمج `SaudiRiyalFont` المعمارية
1. **إدراج الخط محلياً وبترخيص موثق (Offline Bundled Asset):**
   - إضافة ملف الخط المحلي السليم `app/src/main/res/font/saudi_riyal.ttf` (بعد فحص سلامة جدول `cmap` والتأكد من ترخيصه الرسمي للاستخدام المضمن مثل SIL OFL / الترخيص الرسمي لرمز الريال السعودي، وتوثيق المرجع والترخيص في السجل).
   - العمل 100% دون إنترنت ودون استخدام Downloadable Fonts.
2. **التطبيق الانتقائي للرمز فقط (Strict Glyph-Only Isolation):**
   - **لا يتم استبدال** `Cairo` / `Tajawal` / `Almarai` / `Readex Pro` / `Amiri` / `Custom` في `Type.kt`.
   - يُعرّف `val SaudiRiyalFontFamily = FontFamily(Font(R.font.saudi_riyal))` بشكل مستقل ومساند داخل `Type.kt`، ولا يُضاف كخيار في قائمة خطوط النصوص العامة.
   - إنشاء مزود حالة خفيف (`SaudiRiyalFontSupport`) يفحص عند التشغيل (وكذلك في بيئات الاختبار) سلامة تحميل `R.font.saudi_riyal` وتوفر الرمز داخل `Typeface` (عبر فحص `Paint.hasGlyph(symbolGlyph)` على المحرف المعتمد لرمز الريال مثل `\u20C1` أو الرمز الموجود في الخط).
3. **نموذج العرض المركزي الموحد (`CurrencyRenderer` / `MoneyText`):**
   - **في قاعدة البيانات:** تبقى جميع المبالغ أرقاماً صافية (`Double`) دون أي تغيير أو تخزين لرمز الخط.
   - **في Compose (`MoneyText` و`rememberCurrencyAnnotatedString`):**
     - دالة مركزية تستقبل `amount: Double`, `currencyCode: String`, `currencySymbol: String`, `style: TextStyle`, `color: Color`, `languageCode: String` (و`numberFormatMode`).
     - عند كون العملة ريال سعودي (`currencyCode == "SAR"` وأداة الخط محملة وسليمة ويدعم الخط الرمز): تبني `AnnotatedString` يعرض الرقم بخط التطبيق الحالي (`MaterialTheme.typography`) ويطبق `SpanStyle(fontFamily = SaudiRiyalFontFamily, fontSize = opticalScaledSize)` على رمز الريال **فقط**، مع عزل اتجاه النص (`\u2066...\u2069`) ومحاذاة خط الأساس (`BaselineShift` مدروس عند الحاجة) لضمان تناسق الحجم والارتفاع في العناوين (`displayLarge`, `headlineMedium`)، البطاقات (`titleMedium`), والجداول الصغيرة (`labelSmall`) في RTL وLTR.
     - **حقول الإدخال المالية (`MoneyFieldComponent`):** تعرض رمز الريال بخط `SaudiRiyalFont` في `suffix` / `trailingIcon` أو `VisualTransformation` بصرية دون تعديل القيمة النصية الرقمية التي يكتبها المستخدم أو يتسلمها الـ `ViewModel`.
     - **البديل الآمن (`Fallback`):** إذا فشل تحميل الخط أو لم يدعم الجليف أو اختار المستخدم عملة أخرى أو رمزاً مخصصاً، يعود تلقائياً وبأمان إلى `"ر.س"` (أو الرمز المحدد).
4. **التغطية الشاملة لجميع شاشات المبالغ:**
   - بطاقات لوحة التحكم (`DashboardScreen`), بطاقات وأسعار العقارات والوحدات (`PropertiesScreen`, `UnitDetailScreen`), عقود المستأجرين والرسوم (`TenantsScreen`, `TenantDetailAndEviction`), الدفعات والمصروفات والالتزامات والمشتريات والرواتب (`FinancialsScreen`, `ArchiveAndCollectionsScreens`, ونماذج الإدخال الموحدة), عروض التسويق والمهتمين (`MarketingScreen`, `MarketingLeadsComponents`), الرسوم البيانية والتقارير (`ReportsScreen`), معاينة الإيصال (`ReceiptCustomizationCard`), وقوالب التواصل (حيث في النصوص العادية/واتساب غير الداعمة للخط المضمن يُستخدم النص الآمن `"ر.س"`).
5. **التكامل المستقل في `ReportExporter.kt` (PDF & الإيصالات والطباعة):**
   - إنشاء مساعد `ReportCurrencyFormatter(context, settings)` يجهز `Typeface` لخط `saudi_riyal.ttf` عبر `ResourcesCompat.getFont(context, R.font.saudi_riyal)` وفحص `Paint.hasGlyph`.
   - ترقية `buildLayout(text: CharSequence, ...)` في `ReportExporter.kt` ليقبل `CharSequence` (بدلاً من `String` فقط)، واستخدام `SpannableStringBuilder` مع `CompatTypefaceSpan(saudiRiyalTypeface)` (مبني على `MetricAffectingSpan` المتوافق مع `minSdk = 24`) يغلف رمز الريال السعودي فقط داخل كل مبلغ في:
     - التقرير المالي الشامل (`generateFinancialReportPdf`) — بطاقة الملخص، جدول السندات، قسم المصروفات، قسم العقود.
     - ملخص العقود (`generateContractsSummaryPdf`).
     - سند القبض الفردي / الإيصال (`generateSingleReceiptPdf`) بجميع قوالبه الثلاثة (`CLASSIC_EMERALD`, `MODERN_MINIMAL`, `EXECUTIVE_BORDERED`).
   - مع التحقق الآمن في بيئة Robolectric/أجهزة منخفضة الموارد بحيث لو تعذر تحميل الخط يُستبدل الرمز بـ `"ر.س"` دون أي انهيار.

---

## 7. خطة ترحيل قاعدة البيانات والنسخ الاحتياطي (Room & Backup Migration Plan)

### 7.1 المبادئ الحاكمة
- **صفر فقدان بيانات:** عدم حذف أو استبدال `emerald_estate_db` أو أي من الجداول الـ 18 الحالية.
- **لا DDL ديناميكي:** لن يتم توليد `ALTER TABLE ADD COLUMN` لحقول المستخدم المخصصة.
- **مفتاح مرجعي ثابت:** جميع التصنيفات والحقول تعتمد على `stableKey / stableId` وليس النصوص المترجمة.

### 7.2 الجداول الجديدة المخططة (بدءاً من `MIGRATION_12_13` و`MIGRATION_13_14` حسب تسلسل المراحل)

#### حزمة البنية الموحدة والنماذج والمسودات والتخصيص والتدقيق:
1. **`form_configs` (`FormConfigEntity`):** إعدادات كل نموذج (`formType`, `displayOrder`, `isEnabled`, `defaultSectionLayout`, `updatedAtMillis`).
2. **`custom_field_definitions` (`CustomFieldDefinitionEntity`):** `fieldKey` (PK/Unique مع `formType`)، `labelAr`, `labelEn`, `descriptionAr`, `descriptionEn`, `fieldType`, `isVisible`, `displayOrder`, `isRequired`, `isCoreProtected`, `defaultValue`, `validationRulesJson`, `optionsJson`, `visibilityRulesJson`, `source` (`SYSTEM`/`CUSTOM`), `isArchived`.
3. **`custom_field_values` (`CustomFieldValueEntity`):** تخزين مرن EAV مفهرس (`entityType`, `entityId`, `fieldKey`, `valueText`, `valueNumber`, `valueDateMillis`, `updatedAtMillis`).
4. **`category_items` (`CategoryItemEntity`):** تصنيفات موحدة مفصولة النطاقات (`domain`: `EXPENSE_CATEGORY`, `OBLIGATION_CATEGORY`, `OTHER_INCOME_CATEGORY`, `PROPERTY_TYPE`, `UNIT_TYPE`, `MAINTENANCE_ISSUE_TYPE`, `SUPPLIER_TYPE`, `TASK_CATEGORY`, `TEMPLATE_CATEGORY`): `stableKey`, `nameAr`, `nameEn`, `extraTranslationsJson`, `iconKey`, `colorHex`, `sortOrder`, `isHidden`, `source` (`SYSTEM`/`CUSTOM`).
   - تُزرع القيم الافتراضية المطلوبة حرفياً عبر الترحيل `Migration` دون تكرار وبمفاتيح ثابتة.
5. **`payment_method_configs` (`PaymentMethodConfigEntity`):** طرق الدفع الخمس الافتراضية (`BANK_TRANSFER` تحويل بنكي، `CLIQ` كليك، `CHEQUE` شيك، `EFAWATEERCOM` إي فواتيركم، `CASH` نقداً) + المخصصة، مع `subFieldsSchemaJson`، `isHidden`, `sortOrder`, `source`.
   - مع إضافة أعمدة اختيارية آمنة عبر `ALTER TABLE payments ADD COLUMN ...` لالتقاط لقطة طريقة الدفع وقت التنفيذ (`paymentMethodKey`, `paymentMethodLabelArSnapshot`, `paymentMethodLabelEnSnapshot`, `paymentMethodDetailsJson`, `reversedPaymentId`, `isReversed`).
6. **`form_drafts` (`FormDraftEntity`):** جدول المسودات الموحد لحالات (`DRAFT`, `RESUMING`, `COMPLETED`, `APPROVED`) كما فُصّل في القسم 5.
7. **`attachments` (`AttachmentEntity`):** جدول موحد للمرفقات (`ownerType`, `ownerId`, `draftId`, `role` مثل `ID_DOC`/`BEFORE_PHOTO`/`AFTER_PHOTO`/`INVOICE`/`CONTRACT`/`RECEIPT`, `localPath`, `fileName`, `mimeType`, `sizeBytes`, `isArchivedHistoric`, `createdAtMillis`).
8. **`activity_audit_logs` (`ActivityAuditLogEntity`):** سجل العمليات المستقل (`actionType`, `entityType`, `entityId`, `summaryAr`, `summaryEn`, `beforeJson`, `afterJson`, `performedByUserId`, `performedByNameSnapshot`, `reversalReason`, `isUndoable`, `undoneByLogId`, `createdAtMillis`).

#### حزمة الكيانات العقارية والمالية والإدارية الموسعة:
9. **`owners` (`OwnerEntity`):** الملاك وأطراف إدارة الغير (`entityKind`: `INDIVIDUAL`/`COMPANY`, البيانات الشخصية/التجارية، أرقام تواصل متعددة JSON، نسبة/اتفاقية الإدارة).
10. **`suppliers` (`SupplierEntity`):** الموردون والفنيون (`name`, `supplierTypeKey`, أرقام متعددة JSON، البريد، العنوان، الحساب البنكي، الخدمات، الملاحظات).
11. **`parties_people` / توسيع نموذج الأشخاص والشركات الموحد (`PersonProfileEntity` + ربطه بـ `tenants` و`person_unit_roles` و`marketing_leads`):** يمنع تكرار الشخص/الشركة، يدعم الأفراد (الاسم، الجنس، الجنسية، نوع الهوية، الرقم، الإصدار/الانتهاء، هواتف متعددة بـ `+`) والشركات (المنشأة، النوع، السجل التجاري وتاريخه/انتهائه، الممثلين والمسؤولين المتعددين). تبقى سجلات `tenants` القديمة مقروءة ومتزامنة دون كسر أي رابط حالي!
12. **`lease_contracts` (`LeaseContractEntity`):** نموذج العقود المتعددة الوحدات والأطراف (مع الاحتفاظ بجدولي `lease_contracts_units` و`lease_contract_parties` وربط `ejarContractNumber` اختيارياً مع التمييز الصريح عن العقود الرسمية في منصة إيجار).
13. **`maintenance_orders` (`MaintenanceOrderEntity`)** + **`maintenance_parts` (`MaintenancePartEntity`):** أوامر الصيانة، صور قبل/بعد، الفني، المورد، الأولوية، الحالة، تكلفة العمل + قطع الغيار + ربط `linkedExpenseId` لضمان **عدم احتساب التكلفة مرتين** في التقارير المالية!
14. **`purchase_invoices` (`PurchaseInvoiceEntity`)** + **`purchase_items` (`PurchaseItemEntity`):** فواتير المشتريات متعددة الأصناف مع حساب المجموع والضريبة والخصم تلقائياً، وربط اختياري بمصروف بدون ازدواج حسابي.
15. **`property_obligations` (`PropertyObligationEntity`):** التزامات العقار (مقاول، قرض بنكي، أقساط شراء، صيانة كبيرة، أخرى) منفصلة تماماً عن المصروفات التشغيلية.
16. **`other_incomes` (`OtherIncomeEntity`):** الإيرادات خارج الإيجار (بدل أضرار، تسوية، رسوم، دخل آخر) منفصلة عن تحصيل الإيجار.
17. **`employees` (`EmployeeEntity`)** + **`payroll_records` (`PayrollRecordEntity`):** الموظفون (مالك، محاسب، مشرف، مسوق، فني صيانة، موظف نظافة، آخر) وربط الرواتب والمصروفات والمهام بالموظف والصلاحيات.

### 7.3 ترقية `BackupManager` (v7 → v8)
- تضمين جميع الجداول الجديدة وإعدادات النماذج والحقول المخصصة والتصنيفات وطرق الدفع والمسودات وسجل العمليات والمرفقات (مع تضمين/حفظ مسارات المرفقات بشكل متوافق).
- الحفاظ الكامل على استيراد النسخ الاحتياطية السابقة (`SCHEMA_VERSION <= 7`) دون فشل، مع تهيئة القيم الافتراضية تلقائياً.

---

## 8. تفاصيل مراحل التنفيذ ومعايير القبول والاختبارات

### المرحلة 0 / A: فحص المشروع وتوثيق الوضع الحالي ✅ `[مكتملة]`
- **المخرجات:** `SMART_FORMS_2030_IMPLEMENTATION_PLAN.md`, `SMART_FORMS_2030_CHANGELOG.md`, تقرير التحليل المقدم للمستخدم.
- **معيار القبول:** مراجعة شاملة لـ 100% من الشاشات، النماذج، المكونات، الجداول، الخطوط، التقارير، والاختبارات قبل أي تعديل كودي.

### المرحلة 1: حماية المشروع والبيانات وقاعدة الاختبار ✅ `[مكتملة]`
- **الإجراءات المنفذة:**
  - إنشاء نسخة احتياطية كاملة للمشروع قبل أي تعديل (`backups/phase1_baseline_project_snapshot.tar.gz` — 129 ملفاً + بصمات SHA-256) مع الإبقاء على `UserAndAboutScreens.kt` وشاشات الإدخال وقاعدة البيانات الإنتاجية (`v12`) دون تعديل في هذه المرحلة.
  - توثيق وعزل أعطال خط الأساس المسبقة (`.env.example` الفارغة و16 خطأً مسبقاً + 4 إخفاقات مسبقة داخل `MicrosoftToDoComprehensiveAuditTest.kt` فقط).
  - إنشاء وتشغيل `Phase1DatabaseProtectionAndMigrationTest.kt` (زرع الـ 18 جدولاً، النسخ الاحتياطي الثنائي وJSON والاستعادة، `MIGRATION_11_12` الحقيقي، وتجربة الترحيل الأمامي `v12 → v13 Dry-Run` بدون فقدان أو تكرار ومع تراجع آمن عند الفشل).
  - فحص `SaudiRiyalFont` (سلامة SFNT، ترخيص SIL OFL 1.1، وجليف `U+20C1` و`U+E900`) وإضافته لموارد التطبيق (`saudi_riyal.ttf`, `saudi_riyal_bold.ttf`, `SAUDI_RIYAL_FONT_OFL_LICENSE.txt`).
- **الاختبارات:** تشغيل كامل الـ 15 ملف اختبار (`96` نجاحاً من أصل `100` — جميع الإخفاقات الـ 4 مسبقة ومحصورة في `MicrosoftToDoComprehensiveAuditTest.kt`، و`86/86` نجاح في الـ 13 ملفاً الأصلية الأخرى، و`4/4` نجاح في اختبارات المرحلة الأولى).
- **معيار القبول:** نجاح النسخ والاستعادة والترحيل التجريبي على الـ 18 جدولاً دون فقد صف واحد أو تكرار، ونجاح `compile_applet`.

### المرحلة B: البنية الموحدة (`SMART FORMS ENGINE`) + المكتبة المشتركة + `SaudiRiyalFont` الأساسي ✅ `[مكتملة]`
- **المخرجات والملفات المنفذة:**
  - حزمة `com.example.forms/`: `FormSchema.kt`, `FormEngine.kt`, `FormDataManager.kt`, `DynamicVisibilityRules.kt`, `ValidationEngine.kt`, `AttachmentManager.kt`, `SmartSelection.kt`, `FieldComponentsLibrary.kt`, `FormRenderer.kt`, `PilotFormSchemas.kt`.
  - دمج `SaudiRiyalFontFamily` و`SaudiRiyalFontSupport` في `Type.kt` دون المساس بـ `Cairo` و`Tajawal` وبقية خطوط التطبيق، وإنشاء `ui/components/CurrencyComponents.kt` (`CurrencyDisplayHelper`, `MoneyText`, `SaudiRiyalBadgePill`, `MoneyFieldComponent`, `SaudiRiyalTypefaceSpan`, `PdfCurrencyHelper`) مع دعم `U+20C1` والبديل الآمن `"ر.س"`.
  - تشغيل **نموذجين تجريبيين فقط**: `ExpenseFormSheet` (`ExpenseFormSheet.kt`) و`PropertyFormSheet` (`PropertiesScreen.kt`) عبر `FormEngine` + `FormRenderer` مع إبقاء بقية النماذج الـ 10 وRoom v12 دون تعديل.
- **الاختبارات:**
  - `PhaseBFormsEngineAndCurrencyTest`: **`7 / 7` ناجحة (100%)** تغطي `ValidationEngine`، `DynamicVisibilityRules`، `AttachmentHelper`، `SmartSelection`، `MoneyText`/`MoneyFieldComponent`، `PdfCurrencyHelper` + `PdfDocument`، والنموذجين التجريبيين.
  - استمرار نجاح `FormsInteractionRobolectricTest` (`13/13`) و`PropertyUnitWorkflowRobolectricTest` (`10/10`) و`Phase1DatabaseProtectionAndMigrationTest` (`4/4`) وإجمالي `103/107` (الفشل الـ 4 المسبق محصور في `MicrosoftToDoComprehensiveAuditTest.kt`).
- **معيار القبول:** نجاح النموذجين على نفس المحرك مع الحفاظ على `testTag` و`ImeAction` وتجربة Glass Morphism 3.0 واجتياز جميع الاختبارات الجديدة وخط الأساس.

### المرحلة E (الأساسية المبكرة): نظام المسودات الموحد ووظيفة «استكمال» `[لم تبدأ]`
- **المخرجات:**
  - `FormDraftEntity`, `FormDraftDao`, `DraftManager`, وشاشة موحدة للمسودات (`DraftsScreen` متاحة من «المزيد» وشريط سريع).
  - دعم الحالات الأربع: `مسودة (DRAFT)`, `قيد الاستكمال (RESUMING)`, `مكتمل (COMPLETED)`, `معتمد (APPROVED)`.
  - الحفظ التلقائي المستمر عند التعديل وأثناء الاستكمال، زر «استكمال» لاستعادة كافة الحقول/التصنيفات/الاختيارات/المرفقات/العلاقات/الحقول المخصصة/الشرطية في نفس المسودة دون تكرار.
  - منع اعتماد المسودة الناقصة مع إبراز الحقول الناقصة، وتحويلها ذرياً لمرة واحدة فقط بعد الاعتماد مع إزالتها من المسودات النشطة وتسجيل الأثر.
- **الاختبارات المطلوبة:**
  - حفظ تلقائي، إغلاق الشاشة، إغلاق وإعادة إنشاء مثيل التطبيق/قاعدة البيانات واستعادة المسودة.
  - اختبار «استكمال» وتحديث نفس المسودة دون إنشاء سجل مكرر.
  - اختبار الاعتماد المزدوج (منع التكرار)، واختبار استثناء المسودات من التقارير والأرصدة المالية قبل الاعتماد.
- **معيار القبول:** إغلاق التطبيق وإعادة تشغيله يستعيد المسودة بدقة 100% دون فقدان أو تكرار أو أثر مالي سابق للاعتماد.

### المرحلة C: توحيد جميع شاشات الإدخال (القديمة والجديدة) على المحرك الموحد `[لم تبدأ]`
- **الموجة 1 (الأساسية):**
  - العقار (إضافة صفة العقار وحقولها الشرطية + ربط المالك)، الوحدة (فصل نوع الوحدة + المساحة والغرف والعدادات والمرفقات)، الشخص/الشركة الموحد (منع التكرار، هواتف بـ `+`، ممثلو الشركة، أيقونات الجنسية)، المستأجر (ربط عدة وحدات دون نسخ الشخص + تمييز الساكن عن المسدد + تنبيه عدم اعتبار الربط عقداً رسمياً)، المهتم (مبني على نفس منطق الشخص/الشركة + تحويل آمن لمستأجر).
- **الموجة 2 (المالية والعملياتية والإدارية):**
  - العقود الموحدة متعددة الوحدات والأطراف، الدفعات (دعم الدفعات الجزئية/المتبقية + طرق الدفع الـ 5 بحقولها + مرفقات)، الإيصالات (التطوير مع حماية السجلات القديمة)، الصيانة (صور قبل/بعد، قطع غيار، ربط المصروف بدون ازدواج حسابي)، المصروفات، المشتريات (أصناف متعددة + ضريبة + خصم)، الموردون، الموظفون والرواتب، المهام (ربط العقار/الوحدة/الموظف + المرفقات + سجل التحديثات)، التزامات العقار، الإيرادات خارج الإيجار، وعروض التسويق.
  - تعميم مكون `MoneyText` وحقول المبالغ عبر جميع هذه الشاشات والبطاقات.
  - إضافة نموذج جديد موثق بالخطوات كمثال عملي (`FormDevelopmentGuide` / مثال فعلي مدمج).
- **الاختبارات:** CRUD + علاقات N:M + منع التكرار + مسودات + جميع اختبارات `FormsInteractionRobolectricTest` محدثة ومجتازة.
- **معيار القبول:** كل نموذج إدخال في التطبيق يعمل عبر `FormEngine` مع بقاء كافة وظائفه القديمة وسلامة العلاقات.

### المرحلة D: مركز تخصيص النماذج والتصنيفات وطرق الدفع وقوالب الرسائل `[لم تبدأ]`
- **المخرجات:**
  - قسم **«مركز تخصيص النماذج»** داخل شاشة «المزيد» (`MoreScreen`).
  - إدارة النماذج (ترتيب، إظهار/إخفاء، إلزامية مع حماية الحقول الأساسية، معاينة حية، استعادة افتراضية).
  - إدارة الحقول المخصصة بكل الـ 15 نوعاً + الحقول الشرطية + تخزين `EAV` آمن + تحذير تغيير النوع غير المتوافق + الاحتفاظ بالقيم عند الإخفاء.
  - إدارة التصنيفات الافتراضية والمخصصة بالمعرفات الثابتة (المصروفات، الالتزامات، الدخل خارج الإيجار، أنواع العقارات، أنواع الوحدات المنفصلة) — إخفاء/استعادة/إعادة ترتيب دون كسر السجلات التاريخية.
  - إدارة طرق الدفع (الـ 5 الافتراضية + مخصصة + حقول إضافية + لقطة تاريخية بالدفعات).
  - إدارة قوالب الرسائل (نسخة عربية مستقلة ونسخة إنجليزية مستقلة، فحص المتغيرات `{tenant_name}` إلخ، التنبيه عند متغير غير معروف، الحفاظ على القوالب القديمة).
- **الاختبارات:** إضافة/تعديل/إخفاء/استعادة التصنيفات وطرق الدفع والحقول المخصصة، التحقق من الانعكاس الفوري في النماذج وبقاء البيانات التاريخية.
- **معيار القبول:** أي تعديل في مركز التخصيص ينعكس فوراً في النموذج المرتبط دون تعديل كود أو فقد بيانات.

### المرحلة F: نظام التراجع (`Undo/Redo`) + سجل العمليات (`ActivityAuditLog`) + الصلاحيات `[لم تبدأ]`
- **المخرجات:**
  - `UndoRedoManager` و`ActivityAuditManager` + شاشة سجل الأنشطة وتفاصيل التغييرات (القيمة السابقة/الجديدة، الوقت، المنفذ، السبب).
  - أزرار تراجع/إعادة تظهر فقط عند صلاحية التنفيذ وتفحص تعارض العلاقات.
  - **الضوابط المالية الصارمة:** الدفعات/الإيصالات المعتمدة لا تُحذف بصمت؛ التراجع عنها يُنشئ قيد إلغاء/عكس موثقاً ويُبرز الحالة مع حفظ الأثر التاريخي.
  - تفعيل صلاحيات `UserRole` على الحذف، الإلغاء المالي، وتخصيص النماذج.
- **الاختبارات:** تراجع وإعادة على الإضافة/التعديل/الحذف/التصنيفات/الحقول المخصصة/العمليات المالية (مع التحقق من إنشاء قيد عكس لا حذف صامت) + اختبارات الصلاحيات.
- **معيار القبول:** التراجع والإعادة الفعليان مع سلامة العلاقات والأثر المالي.

### المرحلة G: التكامل مع التقارير والبحث والتصفية و`SaudiRiyalFont` في PDF/الإيصالات `[لم تبدأ]`
- **المخرجات:**
  - تطبيق `SaudiRiyalFont` في `ReportExporter.kt` (`generateFinancialReportPdf`, `generateContractsSummaryPdf`, `generateSingleReceiptPdf`) عبر `StaticLayout` + `SpannableStringBuilder` + `CompatTypefaceSpan` (للرمز فقط، مع بديل `"ر.س"`، ودعم RTL/LTR والأرقام العربية/اللاتينية وأحجام الخطوط المختلفة).
  - ربط التصنيفات الجديدة والحقول المخصصة بالبحث، التصفية، تفاصيل السجلات، ملخصات لوحة التحكم، والتقارير (مع ضمان عدم احتساب الصيانة المرتبطة بمصروف مرتين، وعدم خلط الالتزامات أو الدخل الآخر مع الإيجارات والمصروفات).
  - تحديث `BackupManager` إلى الإصدار 8.
- **الاختبارات:** اختبارات `ExportVerificationRobolectricTest` موسعة لتوليد PDF والإيصالات بـ `SaudiRiyalFont` والتحقق من سلامة الـ `Spannable` وحسابات التقارير بعد الدمج + اختبار النسخ الاحتياطي والاستعادة v7 وv8.
- **معيار القبول:** ظهور الحقول المخصصة والتصنيفات في التفاصيل والبحث والتقارير، وتوليد PDF/إيصالات صحيحة بالرمز السعودي بدون ازدواجية حسابية.

### المرحلة H: الاختبار النهائي والتوثيق والتسليم `[لم تبدأ]`
- **المخرجات:** تشغيل شامل لكل اختبارات الوحدة وRobolectric (`gradle :app:testDebugUnitTest`) + بناء التطبيق (`compile_applet`)، فحص الواجهة العربية (RTL) والإنجليزية (LTR)، فحص التوافق والترحيل والاستعادة، وتحديث `SMART_FORMS_2030_CHANGELOG.md` و`SMART_FORMS_2030_IMPLEMENTATION_PLAN.md` بحالة جميع المهام والأخطاء المصلحة.
- **معيار القبول:** نجاح فعلي 100% للبناء ولكل الاختبارات دون استثناء.

---

## 9. الملفات المتوقع تعديلها أو إنشاؤها مستقبلاً (خريطة مبدئية)
- **تعديل (قائمة لاحقة في المراحل B–G):**
  - `app/src/main/java/com/example/data/local/`: `Entities.kt`, `Daos.kt`, `AppDatabase.kt`, `PropertyRepository.kt`, `SettingsDataStore.kt`
  - `app/src/main/java/com/example/ui/theme/`: `Type.kt`, `Theme.kt`
  - `app/src/main/java/com/example/utils/`: `Formatters.kt`, `ReportExporter.kt`, `BackupManager.kt`
  - `app/src/main/java/com/example/ui/`: `MainViewModel.kt`, `components/CommonComponents.kt`, وجميع الشاشات المتأثرة (`MainActivity.kt`, `DashboardScreen.kt`, `PropertiesScreen.kt`, `UnitDetailScreen.kt`, `TenantsScreen.kt`, `TenantDetailAndEviction.kt`, `FinancialsScreen.kt`, `ExpenseFormSheet.kt`, `MarketingScreen.kt`, `MarketingLeadsComponents.kt`, `ArchiveAndCollectionsScreens.kt`, `CalendarAndTemplatesScreens.kt`, `ReportsScreen.kt`, `ReceiptCustomizationCard.kt`, `SettingsScreen.kt`, `MoreScreen.kt`, `UserAndAboutScreens.kt`)
  - `app/src/main/java/com/example/localization/`: `AppStrings.kt`, `LocalizedEnums.kt`
- **إنشاء جديد (في المراحل B–G):**
  - `app/src/main/res/font/saudi_riyal.ttf` (مع توثيق الترخيص)
  - `app/src/main/java/com/example/forms/` (محرك النماذج، المكتبة، القواعد، التحقق، التخصيص، المسودات، المرفقات، التدقيق والتراجع)
  - `app/src/main/java/com/example/ui/components/CurrencyComponents.kt`
  - `app/src/main/java/com/example/ui/screens/` (شاشات: `FormCustomizationCenterScreen.kt`, `DraftsScreen.kt`, `ActivityAuditLogScreen.kt`, `EntitiesManagementScreens.kt` للملاك/الموردين/الموظفين/الصيانة/المشتريات/العقود/الالتزامات/الدخل الآخر)
  - ملفات اختبارات شاملة جديدة في `app/src/test/java/com/example/` (الترحيل، المحرك، المسودات بعد إعادة التشغيل، التراجع المالي، التخصيص، و`SaudiRiyalFont` في الواجهة وPDF).
