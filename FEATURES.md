# MAYA + JARVIS — Feature status

Non-root app hai. Sirf official Android API use hoti hai: AccessibilityService,
Device Admin (screen off), overlay cursor, foreground service (mic), TTS,
SpeechRecognizer, PackageManager. Koi root, lock bypass ya panel nahi.

## Kya kaam karega
- **Home:** cyberpunk neon UI, MAYA/JARVIS duo photo, bada mic, waveform,
  status card, Home/Chat/History/Settings. Floating arrow cursor sirf ➤.
  Upar wala Listening card aur cursor **touch-through** hain — neeche ke
  button ka touch nahi rokte.
- **Settings:** har item dabane par uski asal screen khulti hai —
  Gemini API Manager, AI Model Selection, Voices, Language, Virtual Mouse,
  Background Listening, App Control, Phone Control, Call & Message,
  Chat History & Memory, Theme & Notifications, Privacy & Security.
  Har setting save hoti hai, fake button nahi.
- **Gemini brain:** 4 key tak add/edit/delete, pehli key default
  ("Default" dabakar badlo), ek key ki limit/error par dusri key apne aap
  chalti hai. Model list se ya naam likh kar chunna, save hota hai.
  Key Android Keystore se encrypt hokar phone me save hoti hai.
  Aakhri Gemini haal (OK / error / quota) API screen par dikhta hai.
- **Bina key ke bhi:** "YouTube kholo", "WhatsApp kholo", Camera, Gallery
  jaise basic command bina AI aur bina Accessibility ke chalte hain.
  Back/Home/tap/scroll ke liye Accessibility chahiye — na ho to app
  saaf bolti hai, chup nahi rehti.
- **Bhasha:** Hindi, English, Hinglish, Bhojpuri, Thethi, Maithili,
  Assamese — jis me bologe usi me jawab (Auto), ya Settings se fix karo.
  Jawab short, 1–3 line, Boss bolkar, dost jaisa.
- **Live voice chat:** Home/Chat me 🔴 Live Voice ek baar dabao, phir Listening → Thinking → Speaking → Listening apne aap chalta rahe, baar-baar mic nahi dabana. Bolte time beech me bolne par (barge-in) ruk kar nayi baat sunti hai, apni awaaz ka echo ignore karti hai. Screen aur notification me phase saaf dikhta hai, notification se bhi band hota hai, bolkar "live band karo" bhi chalega. Network/mic error par saaf bolti hai, crash nahi.
- **Voice:** "Maya" bolne par Maya (female pitch, friendly), "Jarvis"
  bolne par Jarvis (male pitch, professional). Mic dabakar bina naam
  bole bhi baat hoti hai. Background listening foreground service +
  notification ke saath, "stop listening / chup raho / resume listening".
  Barge-in: bolte samay naam ya "stop" bolne par rukti hai.
- **Arrow cursor:** move, tap, double tap, long press, scroll, swipe,
  drag, type, copy/paste, back/home/recents, size, position, show/hide,
  autoclicker interval ke saath.
- **App control:** YouTube/WhatsApp/Chrome/Instagram/Play Store/Facebook/
  Camera/Gallery Open button aur voice command se.
- **Call/Message:** contact se call/SMS/WhatsApp, pehle preview aur
  "haan ya nahi" confirmation, bina permission ke kuch nahi bhejti.
- **Phone control:** Screen Off (Device Admin/Accessibility), Screen On
  ki koshish, Back, Home, Recent, Screenshot, Autoclicker.
- **History/Memory:** save, search, rename, delete, clear, export,
  purani chat se jawab me madad. Chat text encrypt hokar save hota hai.
- **Firebase rasta:** Auth (email/password) + Firestore backup/restore
  REST se, `firestore.rules` me sirf apna data. Project Boss ke Google
  account se banana hoga, Web API key + Project ID app me dalna hoga.
  Abhi koi project connect nahi hai — jhootha connect nahi dikhaya gaya.
  FCM/Storage ke liye Firebase project ke baad google-services setup
  lagega, abhi code me dawa nahi hai.
- **Backend (optional):** `backend/server.js` code repo me hai, secret
  hardcode nahi hai, token Settings se jata hai.

## Android ki rok (saaf baat)
- Restart / Power Off direct nahi hota — power menu khulta hai,
  wahan Boss khud chunta hai.
- Band screen / lock PIN app nahi khol sakta.
- Password/OTP/PIN/UPI/payment/uninstall wali screen par auto tap,
  type, autoclick aur screenshot band rehta hai.
- Boot ke baad mic apne aap shuru nahi hota — notification tap karo.
- Asli female/male awaaz phone ke TTS engine par nirbhar hai,
  pitch se alag ki gayi hai.
- Screen-off listening battery settings par nirbhar hai — app ko
  battery optimization se bahar rakho.

## Build
- Debug APK: GitHub Actions > APK workflow > Artifacts > "apk".
- Release signed APK ke liye Boss ka apna keystore lagega.
  Bina uske signed release ka dawa nahi hai.
- Voice reply: live aur chat dono ka jawab awaaz me bolta hai (MAYA unchi, JARVIS neechi pitch). Media volume band ho to khud badh jata hai. Awaaz engine na ho to Settings > Voices me Google TTS lagane ka rasta dikhta hai. Bolte time mic dobara chalu nahi hota (vivo par awaaz dab jati thi), isliye beech me tokna Settings me on karne par hi chalega.
