# BUBBLE BLAST — Mobile & PC APK Guide (सरल हिंदी में)

> **नया:** Login/Register + cloud progress save जोड़ा गया है। APK बनाने से पहले `FIREBASE_SETUP.md` के 5 steps एक बार कर लें (और `google-services.json` को `app/` में रखें)।

## 1. अपने मोबाइल फोन से APK कैसे बनाएं (बिना PC के)
1. अपने फोन में **github.com** पर फ्री अकाउंट बनाएं और एक नया Repository (जैसे `bubble-blast`) बनाएं।
2. इस `BubbleBlastAndroid.zip` को Extract (Unzip) करें और अंदर की सारी फाइलें उस GitHub repo में upload करें।
3. Repo के **Actions** टैब में जाएं -> यदि workflow न दिखे तो **New workflow -> set up a workflow yourself** दबाएं और `.github/workflows/build-apk.yml` वाली फाइल पेस्ट करके Commit करें।
4. **Build Bubble Blast APK** workflow अपने आप चलेगा (या **Run workflow** दबाएं)। 3–4 मिनट बाद नीचे **Artifacts -> BubbleBlast-APK** से तैयार `.apk` फाइल सीधे फोन में डाउनलोड करके इंस्टॉल कर लें!

## 2. PC पर Android Studio से APK कैसे बनाएं
1. अपने कंप्यूटर पर **Android Studio** (मुफ्त सॉफ्टवेयर) डाउनलोड और इंस्टॉल करें।
2. इस ZIP फाइल को Extract (Unzip) करें और Android Studio में **Open -> BubbleBlastAndroid** चुनें।
3. 2–3 मिनट रुकें ताकि Gradle अपने आप सभी dependencies डाउनलोड कर ले।
4. अपने Android फोन में **Settings -> About Phone -> Build Number** पर 7 बार टैप करके **Developer Options** ऑन करें, फिर **USB Debugging** चालू करें।
5. USB केबल से फोन जोड़ें और Android Studio में ऊपर हरे **Play (▶)** बटन पर क्लिक करें — गेम सीधे आपके फोन में इंस्टॉल हो जाएगा!
6. APK फाइल बनाने के लिए: **Build -> Build Bundle(s) / APK(s) -> Build APK(s)** चुनें।

## 2. AdMob IDs सेटअप (Configured)
1. `AndroidManifest.xml` में आपकी लाइव App ID (`ca-app-pub-9032752850294665~9851875527`) पहले से जुड़ चुकी है।
2. `AdConfig.kt` में `IS_TEST_MODE = false` के साथ आपकी Banner, Interstitial और Rewarded IDs सेट हो चुकी हैं।
3. चेतावनी: जब तक Play Store पर पब्लिश न करें, अपनी असली Ads पर खुद क्लिक न करें (AdMob में अपना फोन Test Device के रूप में जोड़ें)।

## 3. Play Store Publishing Checklist
- [x] Real AdMob App ID और Ad Unit IDs अपडेट किए और `IS_TEST_MODE = false` किया।
- [ ] Signed App Bundle (.aab) बनाया (**Build -> Generate Signed Bundle / APK**)।
- [ ] 512x512 App Icon, Feature Graphic (1024x500), और कम से कम 4 फोन स्क्रीनशॉट तैयार किए।
- [ ] Privacy Policy URL और Data Safety फॉर्म भरा।
- [ ] Google Play Console में Internal Testing से चेक करके Production में पब्लिश किया।
