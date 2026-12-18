# Login + Progress Save — Firebase Setup (sirf ek baar)

Game mein ab ID + password login hai. Progress (levels, stars, coins, power-ups)
Firebase mein save hoti hai, to kisi bhi phone par login karte hi wapas aa jati hai.
Iske liye ye 5 steps ek baar karne hain (free plan kaafi hai):

1. https://console.firebase.google.com par jao -> **Add project** (naam: BubbleBlast).
2. Project mein **Add app -> Android** dabao.
   - Package name bilkul ye likho: `com.bubbleblast.game`
   - **google-services.json** download karo.
3. Ye file `app/` folder mein rakho: `BubbleBlastAndroid/app/google-services.json`
   (GitHub repo mein bhi isi jagah upload karna).
4. Console mein **Build -> Authentication -> Get started -> Sign-in method ->
   Email/Password** ko **Enable** karo (sirf pehla toggle; "Email link" nahi).
5. Console mein **Build -> Firestore Database -> Create database**
   (production mode) -> phir **Rules** tab mein `firestore.rules` file ka content paste karke **Publish** karo.

Phir pehle jaisa APK build karo (GitHub Actions ya Android Studio).

## Kaise kaam karta hai
- Player ID (jaise `rahul123`) ke peeche hidden email `rahul123@bubbleblast.app` banta hai.
  Player ko email dene ki zarurat nahi.
- ID: 3-20 characters (a-z, 0-9, _ . -). Password: kam se kam 6 characters.
- Password reset nahi hai (email nahi hai), isliye player ko password yaad rakhna hoga.
- Game mein koi level jeetne ya coins badalne par progress 2 second ke andar cloud mein save ho jati hai.
- Settings -> LOGOUT se account badal sakte ho.
