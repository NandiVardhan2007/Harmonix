# 🛡️ Harmonix Privacy Policy & Open-Source Transparency

**Last Updated**: August 30, 2026  
**App Version**: 1.0.4

---

## 1. 🌐 Zero Tracking & No Telemetry
Harmonix is built with an absolute commitment to **user privacy**:
* **No Analytics**: We do not include Google Analytics, Firebase, Mixpanel, Sentry, or any third-party telemetry SDKs.
* **No User Accounts or Tracking**: Harmonix requires **no registration, no login, no email, and no phone number**.
* **Zero Logging of Listening Habits**: What you search, stream, download, or like stays entirely on your personal device.

---

## 2. 📱 Local Device Storage
All application state is saved locally on your device:
* **Liked Songs & Playlists**: Stored locally in your device's sandbox via SQLite / SharedPreferences.
* **Offline Audio & Lyrics**: Saved directly to your device's app storage directory.
* **API Keys (Gemini / AI Translation)**: If you provide custom API keys, they are stored strictly in local device storage and are only used for direct communication with the respective AI provider.

---

## 3. 🔍 Network Requests & Public APIs
Harmonix communicates with the following endpoints solely to fetch audio, metadata, and lyrics on demand:
* **JioSaavn & YouTube Music**: Public streaming endpoints used exclusively to stream the songs you search for.
* **LRCLib, KuGou, Paxsenix**: Open lyrics APIs queried to fetch synchronized timestamps.
* **GitHub Releases API**: Queried only when checking for app updates.

No personal identifiers, IP logs, or device fingerprints are stored or sold by the Harmonix team.

---

## 4. 💖 Open-Source & Community Driven
Harmonix is 100% open-source under the **MIT License**. The complete source code is public and auditable by anyone.

If you have questions regarding this Privacy Policy, please open an issue on GitHub.
