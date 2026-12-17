# تعليمات وتوجيهات التطوير الدائمة لمشروع "سبح بخشوع" (Google Play Guidelines)

تُطبَّق هذه التعليمات تلقائياً في كل عملية تحديث، صيانة، أو إضافة ميزات جديدة لضمان الامتثال التام لسياسات وتوصيات **Google Play Console** ومنع تكرار التحذيرات:

---

## 0. قاعدة الاستمرارية الصارمة ومنع انقطاع خادم Antigravity (CRITICAL CONTINUITY RULE)
- **حظر تشغيل `run_command` داخل وضع العزل (`BypassSandbox: false`):**
  - في بيئة Windows الحالية، استدعاء `run_command` مع `BypassSandbox: false` يؤدي إلى انهيار فوري لخادم Antigravity وإعادة تشغيله (`server restart`).
  - **يُمنع منعاً باتاً** استخدام `run_command` لاستكشاف الملفات (`Get-ChildItem`, `dir`, `ls`) أو البحث النصي أو فحص `git status` داخل الـ Sandbox.
- **الاعتماد الحصري على أدوات الملفات المباشرة:**
  - استخدم دائماً `read_file` و `edit_file` و `write_file` لقراءة وتعديل وإنشاء ملفات الكود والواجهات، فهي تعمل مباشرة في الذاكرة دون أي انقطاع.
  - عند الضرورة القصوى لتشغيل بناء المشروع (`gradlew`)، يجب تمرير `BypassSandbox: true` حصرياً.
- **خريطة ملفات المشروع الأساسية (لتفادي البحث الطرفي):**
  - **الشاشة الرئيسية (Android):** `app/src/main/java/com/sabah/bikhushue/HomeActivity.kt`، والواجهات `app/src/main/res/layout/activity_home.xml` و `app/src/main/res/layout/activity_experimental_home.xml`.
  - **مكتبة الأحاديث النبوية ورف الكتب (Android):**
    - النشاط: `app/src/main/java/com/sabah/bikhushue/FortiesHadithActivity.kt`
    - المحولات والنماذج: `HadithBookshelfAdapter.kt`, `FortiesHadithAdapter.kt`, `FortiesHadithItem.kt`, `HadithBook.kt`, `HadithItem.kt`
    - قواعد البيانات: `HadithDatabaseHelper.kt`, `FortiesDatabaseHelper.kt`, `DatabaseDownloader.kt`
    - الواجهات: `app/src/main/res/layout/activity_forties_hadith.xml`, `app/src/main/res/layout/item_hadith_book_shelf.xml`, `app/src/main/res/layout/item_forties_hadith.xml`
  - **تطبيق سطح المكتب والنسخة المحمولة (Desktop & Portable):**
    - الملفات الأساسية: `desktop/src/index.html`, `desktop/src/app.js`, `desktop/src/app.css`, `desktop/main.js`, `desktop/package.json`
    - بناء وتحديث النسخة المحمولة على سطح المكتب: `build_portable_desktop.ps1` و `تشغيل_تطبيق_سطح_المكتب.bat`
  - **البحث الموحد والشريط السفلي:** `GlobalSearchHelper.kt`, `SearchAdapter.kt`, `BottomBarHelper.kt`, `ThemeHelper.kt`

---

## 1. سياسة استهداف أحدث واجهات برمجة التطبيقات (Target SDK & Versioning)
- **مستوى الـ Target SDK:** يجب أن يستهدف التطبيق دائماً أحدث إصدار معتمد من Android (`targetSdk 36` / Android 16/15) مع الحفاظ على `compileSdk 36`.
- **ترقيم الإصدارات:** عند إعداد أي تحديث أو إصدار جديد، يجب ترقية `versionCode` برقم تسلسلي تصاعدي وترقية `versionName` وفقاً لخطة الإصدار في `app/build.gradle`.
- **مكتبات AndroidX:** الحفاظ على تحديث مكتبات AndroidX و Google Material و Lifecycle لتجنب أي تعارضات مع الإصدارات الحديثة لنظام التشغيل.

---

## 2. معايير ميزة "العرض حتى حافة الشاشة" (Edge-to-Edge Compliance)
- **عدم استخدام الخصائص المتوقفة في الثيمات:**
  - يمنع منعاً باتاً إضافة أو إعادة استخدام الخصائص الملغاة في `themes.xml` مثل:
    - `android:statusBarColor`
    - `android:navigationBarColor`
    - `android:windowLightStatusBar`
  - الاعتماد الكامل على نظام Android 15/16 الحديث وإدارة الألوان عبر `ThemeHelper` و `WindowInsetsControllerCompat`.
- **تفعيل Edge-to-Edge في الشاشات:**
  - كل `Activity` جديدة يجب أن تستدعي `enableEdgeToEdge()` قبل `setContentView()`.
  - يجب ضبط الـ `WindowInsets` باستخدام `ViewCompat.setOnApplyWindowInsetsListener` و `WindowInsetsCompat.Type.systemBars()` و `displayCutout()` على العنصر الجذري (Root View) لمنع التداخل مع شريط الحالة أو شريط التنقل السفلي.

---

## 3. إدارة الذاكرة وقواعد الصور النقطية (Bitmap & Memory Guidelines)
- **تقليل دقة وأحجام الصور (No Bloated Drawables):**
  - يمنع وضع صور نقطية خام عالية الدقة (أكبر من 512px أو تتجاوز 100KB) مباشرة في مجلد `res/drawable/`.
  - يجب ضغط وتصغير كافة الصور لتناسب الحجم الفعلي المطلوب للعرض، ويفضل استخدام رسومات الفيكتور (Vector Drawables) كلما أمكن ذلك.
- **أيقونات التطبيق (App Launcher Icons):**
  - يجب أن تتواجد أيقونات التطبيق حصرياً داخل مجلدات الكثافة المخصصة `res/mipmap-*` (`mdpi`, `hdpi`, `xhdpi`, `xxhdpi`, `xxxhdpi`) مع دعم الـ Adaptive Icons (`ic_launcher.xml` و `ic_launcher_round.xml`).
  - يمنع الإشارة لملف صورة خام في `res/drawable/` كأيقونة في `AndroidManifest.xml`.
- **أيقونات الإشعارات (Notification Small Icons):**
  - دالة `setSmallIcon()` في `NotificationCompat.Builder` يجب أن تستخدم **حصرياً** أيقونة فيكتور خفيفة أحادية اللون (24×24dp) مثل `R.drawable.ic_notification_prayer` أو `R.drawable.ic_notification_azkar`.
  - يمنع منعاً باتاً تمرير صور نقطية (PNG/JPG) لـ `setSmallIcon` لتفادي استهلاك مفرط للذاكرة عبر `BitmapFactory`.
- **فك ترميز الصور برمجياً (BitmapFactory & inSampleSize):**
  - عند الحاجة لفك ترميز أي صورة برمجياً من الذاكرة أو الملفات، يجب استخدام دالة حساب معامل التقليص `inSampleSize` عبر `com.sabah.bikhushue.utils.BitmapUtils` لحماية التطبيق من أخطاء الذاكرة (OutOfMemoryError) واستيفاء متطلبات Google Play Vitals.

---

## 4. نظام قواعد البيانات والتنزيل السحابي عند الطلب (On-Demand Cloud Delivery)
- **تقليل حجم حزمة التثبيت (Lightweight App Bundle):**
  - حزمة التطبيق المرفوعة لـ Google Play تحتوي فقط على قاعدة بيانات المصحف الشريف `quran_factory.db` داخل مجلد `assets/` لتمكين القراءة الفورية دون إنترنت.
  - لا يتم تضمين قواعد بيانات ضخمة (مثل موسوعة الأحاديث النبوية) داخل التطبيق لتفادي تضخيم حجم الـ APK/AAB.
- **الاستضافة السحابية على Supabase:**
  - **قاعدة الأذكار والأوراد (`azkar.db`):** تستضاف على مسار Supabase بحجم خفيف (~114KB).
  - **موسوعة الأحاديث النبوية (`hadiths.db.zip`):** تستضاف كملف مضغوط بحجم (~52.4MB) لتقليل استهلاك بيانات المستخدم، وتُفك برمجياً عند التنزيل إلى حجمها الطبيعي (~221MB).
- **فك الضغط وإدارة التخزين (Zip Extraction & Auto Cleanup):**
  - عند تنزيل `hadiths.db.zip`، تتولى دالة `DatabaseDownloader.downloadHadithDb` فك الضغط التلقائي واستخراج ملف `hadiths.db` إلى مسار قواعد بيانات التطبيق الداخلي (`context.getDatabasePath("hadiths.db")`).
  - يجب دائماً حذف الملف المضغوط المؤقت `hadiths_download.zip` فور انتهاء عملية فك الضغط بنجاح لعدم استهلاك مساحة زائدة على هاتف المستخدم.

---

## 5. دليل الميزات الجديدة وكيفية استخدامها (Features & Usage Guide)

### 📖 1. موسوعة الأحاديث النبوية الشاملة والأربعينيات (Hadith & Forties)
- **طريقة الاستخدام:**
  - الدخول من الشاشة الرئيسية عبر بطاقة "الأحاديث النبوية" أو من شريط التنقل.
  - عند الفتح لأول مرة: يظهر للمستخدم إشعار لتنزيل قاعدة البيانات السحابية لمرة واحدة فقط.
  - فور تأكيد التنزيل، يتم التنزيل وفك الضغط تلقائياً وعرض تصنيفات الأحاديث (الأربعين النووية، الأحاديث القدسية، رياض الصالحين، وغيرها).
  - يمكن للمستخدم البحث الفوري داخل نصوص الأحاديث وشروحها دون الحاجة للاتصال بالإنترنت بعد اكتمال التنزيل.

### 📿 2. موسوعة الأذكار والأوراد التفاعلية (Azkar & Adhkar)
- **طريقة الاستخدام:**
  - الدخول عبر بطاقة "الأذكار" من الشاشة الرئيسية.
  - عند الفتح لأول مرة: يتم تقديم خيار تنزيل قاعدة بيانات الأذكار الشاملة (~114KB في ثوانٍ معدودة).
  - تتضمن الأذكار عداداً ذكياً تفاعلياً مع الاهتزاز عند إتمام كل ذكر، وحفظ التقدم تلقائياً لكل جلسة.
  - إمكانية إضافة أذكار وأدعية مخصصة خاصة بالمستخدم وحفظها محلياً.

### 🔍 3. نظام البحث الموحد (Unified Global Search)
- **طريقة الاستخدام:**
  - الضغط على أيقونة البحث في أعلى الشاشة الرئيسية.
  - يتيح التبديل السلس بين التبويبات الأربعة: **القرآن الكريم** | **التفسير** | **الأحاديث** | **الأذكار**.
  - في حال لم تكن قاعدة بيانات الأحاديث أو الأذكار منزلة، يوجه النظام المستخدم لتنزيلها بضغطة زر واحدة لمواصلة البحث بدون إنترنت.
