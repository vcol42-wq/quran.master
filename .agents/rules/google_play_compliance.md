---
description: معايير الامتثال الدائمة لسياسات Google Play (Target SDK, Edge-to-Edge, Memory & BitmapFactory)
always_on: true
---

# معايير الامتثال الدائمة لسياسات وتوصيات Google Play

1. **Target SDK & Versioning**:
   - احرص دائماً على أن يكون `targetSdk` في `app/build.gradle` متوافقاً مع أحدث متطلبات Google Play (`targetSdk 36`).
   - عند إعداد أي تحديث أو إصدار جديد، قم بزيادة `versionCode` برقم تسلسلي ورفع `versionName`.

2. **Edge-to-Edge**:
   - لا تضف أي خصائص متوقفة (Deprecated) إلى `themes.xml` مثل `statusBarColor` أو `navigationBarColor` أو `windowLightStatusBar`.
   - فعّل `enableEdgeToEdge()` في كافة الـ Activities وضبط الـ WindowInsets على العناصر الجذرية.

3. **Memory & Bitmap Optimization**:
   - لا تضع صوراً نقطية غير مضغوطة أو ذات دقة عالية (> 100KB) في مجلد `res/drawable/`.
   - استخدم دائماً مجلدات `res/mipmap-*` لأيقونات التطبيق مع التوافق التكيفي (Adaptive Icons).
   - اجعل أيقونة الإشعار الصغيرة `setSmallIcon()` أيقونة فيكتور خفيفة 24×24dp فقط.
   - في حال فك ترميز صور برمجياً، استخدم دائماً `BitmapUtils` مع معامل `BitmapFactory.Options.inSampleSize`.
