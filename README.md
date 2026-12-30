# MAYA + JARVIS

Boss ka personal voice assistant. Non-root, official Android API,
Kotlin + Jetpack Compose. Maya female dost jaisi, Jarvis male
professional — dono short Hinglish me, Boss bolkar baat karte hain.

## APK kaise milega
GitHub repo > Actions > APK workflow > neeche Artifacts me "apk"
download karo, zip kholo, APK install karo. Ye **debug APK** hai.
Release signed APK ke liye Boss ka apna keystore lagega.

Sideload par Android 13+ me pehle App info > Allow restricted
settings karna pad sakta hai (Accessibility ke liye).

## Pehla setup (phone par)
1. App kholo, Settings > **Gemini API Manager**.
2. "Free key lene ke liye AI Studio kholo" dabao,
   aistudio.google.com/apikey par Create API key, key copy karke
   app me paste karo, **Add key**, phir **Key test karo**.
   Key sirf phone me encrypt hokar save hoti hai, chat me mat bhejo.
3. Settings > **AI Model Selection** me model chuno
   (default `gemini-flash-latest`).
4. Settings > **Privacy & Security** me Accessibility chaloo karo
   (phone control ke liye), overlay permission aur Device Admin
   (screen off ke liye) do.
5. Home par **🔴 Live Voice Chalu Karo** dabao. Phir bina mic dabaye
   lagatar baat hogi: sunegi, sochegi, bolegi, phir apne aap sunegi.
   Bolte time beech me bologe to ruk kar sunegi. Band karne ke liye
   laal **Live Band Karo** button, notification me "बंद करें", ya bolo
   "live band karo".

Bina API key ke bhi basic command chalte hain: app kholo, Camera,
Gallery. AI reply ke liye key chahiye, key galat ho to app saaf
error bolti hai.

## Bolne wale command (misaal)
- "YouTube kholo", "WhatsApp kholo", "Chrome kholo"
- "Free Fire MAX search karo", "neeche scroll karo", "back jao",
  "home jao", "recent apps kholo"
- "Search par tap karo", "likho hello", "screenshot lo"
- "Autoclick chalu karo" / "autoclick band karo"
- "Mummy ko call karo", "Rahul ko whatsapp bolo kal aa raha hu"
  (pehle preview, haan bolne par hi jayega)
- "Stop listening", "chup raho", "resume listening"

## Settings
Har item ki asal screen hai: API keys (4 tak, default key, failover),
model selection, voices (pitch/speed/awaaz), language
(Hindi/English/Hinglish/Bhojpuri/Thethi/Maithili/Assamese),
virtual mouse + autoclicker, background listening, app control,
phone control, call & message, history & memory, theme &
notifications, privacy & security.

## Firebase (optional, abhi connect nahi)
Backup/restore ka rasta code me hai (Auth + Firestore REST).
Boss ke Google account se console.firebase.google.com par free
Spark project banao, Email/Password sign-in chaloo karo, Firestore
banakar `firestore.rules` publish karo, phir app ke
Settings > Privacy & Security > Account aur Sync me Web API key +
Project ID dalo. Paisa wala plan nahi lagega.

## Suraksha
Password/OTP/PIN/UPI/payment/uninstall wali screen par auto tap,
type, autoclick aur screenshot band rehta hai. Call/message bina
confirmation ke nahi jata. Koi secret code me hardcode nahi hai.

Poori feature list aur Android ki rok: [FEATURES.md](FEATURES.md)
Voice reply na aaye to: media volume badhao, Settings > Voices me "MAYA suno" dabakar test karo, phir bhi na aaye to wahi se Google TTS lagao aur Hindi awaaz download karo.
