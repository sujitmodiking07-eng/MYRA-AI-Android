# MYRA AI Android Starter

यह Kotlin + Jetpack Compose आधारित Android starter project है।

## इसमें क्या काम करता है
- Dark MYRA-style home/chat screen
- Gemini API से text chat (API key runtime पर डालें)
- Android Speech Recognizer से voice input
- Android Text-to-Speech से जवाब सुनना
- API key app में hard-code या persist नहीं होती; app बंद होने पर दोबारा डालनी होगी

## Build करने का तरीका
1. ZIP extract करें।
2. Android Studio में `MYRA-AI-Android` folder खोलें।
3. Gradle sync पूरा होने दें।
4. Android SDK Platform 35 install करें, यदि Android Studio मांगे।
5. Build > Build Bundle(s) / APK(s) > Build APK(s) चुनें।
6. APK सामान्यतः `app/build/outputs/apk/debug/app-debug.apk` में बनेगा।

## Gemini API
- Google AI Studio से Gemini API key बनाएँ।
- ऐप खोलकर ऊपर Key आइकन दबाएँ और key डालें।
- Key केवल वर्तमान app session की memory में रहती है।
- यह direct-device demo है। सार्वजनिक/production app के लिए API key को backend/server पर रखें; APK में स्थायी key कभी embed न करें।

## Notes
- Voice recognition Android की उपलब्ध speech service पर निर्भर है और इंटरनेट/भाषा पैक मांग सकती है।
- Visual Lens, deep research, Aura settings और दूसरे apps को नियंत्रित करने वाले advanced features अभी UI placeholders हैं।
- यह starter project है, प्रकाशित/हस्ताक्षरित production APK नहीं।
