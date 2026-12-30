# Feature status (कोई भी अभी build या फोन पर test नहीं हुआ)
Code जोड़ा गया: auto backup, account signup, auto language (Android 14+, फोन पर निर्भर), बीच में टोकना (नाम/stop बोलकर), speech speed, arrow position, enter, history on/off।
## Android सीमाएँ और विकल्प
- Power off/restart: power menu खुलता है, बटन खुद या "click" command से दबाएँ।
- Boot के बाद mic अपने-आप शुरू नहीं: notification पर tap करें।
- Power off फोन नहीं सुनता।
- Noise reduction: Android 13+ पर Settings switch; recognizer का support ज़रूरी। पहचान रुके तो switch बंद करें।
- Screen off listening: फोन/battery settings पर निर्भर; app को battery optimization से बाहर रखें।
- Male/female आवाज़: सिर्फ़ pitch से अलग; असली आवाज़ TTS engine पर निर्भर।
- Lock screen खोलना (PIN) app नहीं कर सकता।

v0.6: Chat/History/Settings tabs, typing box, Gemini से phone command (एक बार में एक), encrypted chat text, battery settings.
v0.8: live sync (app खुली हो या जवाब के बाद, हर 30s), अलग MAYA/JARVIS layout, नई settings, 3 steps तक phone control।
