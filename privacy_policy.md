# Privacy Policy for sabah bikhushue "سبح بخشوع"
**Effective Date:** August 24, 2026

## 1. Overview
"سبح بخشوع" (Sabah Bikhushue) is an Islamic application dedicated to the Holy Quran, Azkar, Prayer times, and Tasbeeh. We place the highest priority on user privacy, transparency, and data security. This Privacy Policy discloses the data we handle, the device permissions requested, and our use of third-party services in full compliance with Google Play Developer policies.

---

## 2. Information Collection, Use, and Storage

### A. Locally Stored Data (Default)
Most features of the application operate entirely on-device and offline. Your Quran reading position, bookmarks, Azkar counters, and local preferences are stored locally on your device in secure app storage.

### B. Optional Cloud Backup & Account Sync (Firebase Auth & Cloud Firestore)
- **What is collected:** If you voluntarily choose to sign in to backup your progress, your email address, user ID, Quran last-read page, Khatma bookmark, and Tasbeeh counters are stored in Google Firebase (Firestore).
- **Purpose:** To enable cross-device synchronization and restore your progress if you change devices.
- **Data Sharing:** We do not sell, rent, or trade your data with any third parties or advertisers.
- **Account Deletion:** Users can sign out or request account and data deletion at any time by contacting our support email.

### C. App Health & Diagnostics (Google Firebase Analytics)
- **What is collected:** Anonymous diagnostic, crash, and usage data (e.g., app launches, operating system version).
- **Purpose:** To monitor stability, fix bugs, and optimize app performance.

### D. Artificial Intelligence Feature (Google Gemini API)
- **Personal API Key:** For the optional Quran Tadabbur (AI assistant) feature, users may provide their own personal Google Gemini API key.
- **Security:** This key is encrypted using Android Jetpack Security (`EncryptedSharedPreferences`) and stored strictly on your device. It is never uploaded to our servers or Firestore.
- **Data Transmission:** When querying, prompts are sent directly from your device to Google Gemini API over encrypted HTTPS.

---

## 3. Device Permissions and Usage
The app requests only minimal permissions required to deliver core functionality in context ("at the moment of need"):

1. **Location (`ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`):**
   - **Purpose:** Used on-device to calculate precise local prayer times and Qibla direction based on geographic coordinates.
   - **Optional:** Location coordinates are not stored externally or tracked. Users can decline this permission and manually select their city from the built-in list.
2. **Notifications (`POST_NOTIFICATIONS`):**
   - **Purpose:** Used to deliver timely prayer time alerts, Athan reminders, and daily Azkar notifications.
3. **Exact Alarms (`SCHEDULE_EXACT_ALARM`):**
   - **Purpose:** Used strictly to trigger prayer Athan alarms at exact times.
4. **Foreground Service for Media Playback (`FOREGROUND_SERVICE_MEDIA_PLAYBACK`):**
   - **Purpose:** Used to play the audio of the Athan and stream Holy Quran recitations continuously in the background while providing an ongoing notification with playback controls (Play/Pause/Stop).
5. **Full-Screen Intent (`USE_FULL_SCREEN_INTENT`):**
   - **Purpose:** Used to display the full-screen Athan alarm dismissal screen when an exact prayer alarm rings while the device is locked.

---

## 4. Third-Party Services
The app integrates the following trusted SDKs and content delivery networks:
- **Google Play Services & Firebase (Authentication, Firestore, Analytics):** [Google Privacy Policy](https://policies.google.com/privacy)
- **Google Gemini API:** [Google API Services User Data Policy](https://developers.google.com/terms/api-services-user-data-policy)
- **Quran Audio CDNs:** Public verified Quran audio servers (e.g., EveryAyah, Mp3Quran) for streaming recitation audio over secure HTTPS.

---

## 5. Children's Privacy
Our application does not knowingly collect personal identifiable information from children under the age of 13.

---

## 6. Contact Us
If you have any questions, concerns, or requests regarding this Privacy Policy or your data, please contact us at:
- **Email:** `vcol42@gmail.com`
- **Developer:** Sabah Bikhushue Team
