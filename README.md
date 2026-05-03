<div align="center">

<!-- Banner -->
<img width="100%" src="https://capsule-render.vercel.app/api?type=waving&color=0:1a1a2e,50:16213e,100:0f3460&height=200&section=header&text=SAHAYAK.ai&fontSize=72&fontColor=e94560&fontAlignY=38&desc=Your%20Intelligent%20Stress%20Companion&descAlignY=58&descColor=a8b2d8&animation=fadeIn" alt="SAHAYAK.ai Banner"/>

<br/>

<!-- Badges -->
![Platform](https://img.shields.io/badge/Platform-Android-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Language](https://img.shields.io/badge/Language-Java-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Python](https://img.shields.io/badge/Python-3.10+-3776AB?style=for-the-badge&logo=python&logoColor=white)
![AI](https://img.shields.io/badge/AI-Groq%20%7C%20LLaMA-FF6B35?style=for-the-badge&logo=meta&logoColor=white)
![License](https://img.shields.io/badge/License-MIT-00D4AA?style=for-the-badge)

<br/>

> **SAHAYAK** *(Hindi: सहायक)* — meaning *"helper"* or *"assistant"* — is an AI-powered mental wellness companion that detects stress patterns, analyzes behavioral signals, and delivers personalized support through intelligent conversation.

<br/>

---

</div>

## ✨ What is SAHAYAK.ai?

SAHAYAK.ai bridges the gap between everyday digital behavior and mental well-being. It silently learns your patterns, identifies stress signatures, and offers timely, empathetic AI-driven guidance — right from your Android device.

No wearables. No subscriptions. Just intelligent, private support.

---

## 🚀 Features

| Feature | Description |
|---|---|
| 🧠 **Behavioral Inference** | Rule-based stress detection using usage patterns & behavioral signals |
| 🤖 **AI Conversations** | Powered by Groq API (LLaMA) for context-aware, empathetic dialogue |
| 📊 **Visual Analytics** | Beautiful stress trend charts via MPAndroidChart |
| 🔒 **Privacy First** | On-device processing — your data stays yours |
| 📱 **Native Android** | Smooth, lightweight Java + XML app with clean Material UI |

---

## 🛠️ Tech Stack

<table>
<tr>
<td valign="top" width="33%">

### 📱 Android App
- **Java** — Core application logic
- **XML** — UI layouts & resources
- **Android SDK** — Native platform APIs
- **MPAndroidChart** — Stress visualizations

</td>
<td valign="top" width="33%">

### 🧠 ML / Logic
- **Python 3.10+** — Model & utilities
- **Rule-based Engine** — Stress signal detection
- **Behavioral Inference** — Pattern recognition

</td>
<td valign="top" width="33%">

### 🤖 AI Integration
- **Groq API** — Ultra-fast LLM inference
- **LLaMA Model** — Conversational AI backbone
- **Contextual Memory** — Session-aware responses

</td>
</tr>
</table>

---

## 📁 Project Structure

```
SAHAYAK.ai/
│
├── android-app/                  # 📱 Android Application
│   ├── activities/               #    Screen controllers
│   ├── layouts/                  #    XML UI definitions
│   ├── utils/                    #    Helper classes
│   └── ...
│
├── ml-model/                     # 🧠 Stress Logic & Processing
│   ├── model.py                  #    Core inference model
│   ├── utils.py                  #    Data processing utilities
│   └── ...
│
└── README.md                     # 📖 You are here
```

---

## ⚙️ Installation Guide

### Prerequisites

Make sure you have the following installed:

- **Android Studio** `Hedgehog` or later
- **Java JDK** `11+`
- **Python** `3.10+`
- **Groq API Key** → [Get one free at console.groq.com](https://console.groq.com)

---

### 1. Clone the Repository

```bash
git clone https://github.com/your-username/SAHAYAK.ai.git
cd SAHAYAK.ai
```

---

### 2. Set Up the ML Model

```bash
# Navigate to the ML module
cd ml-model

# Create a virtual environment (recommended)
python -m venv venv
source venv/bin/activate        # On Windows: venv\Scripts\activate

# Install dependencies
pip install -r requirements.txt

# Configure your Groq API key
cp .env.example .env
# Edit .env and add: GROQ_API_KEY=your_key_here
```

---

### 3. Set Up the Android App

```bash
# Open the project in Android Studio
# File → Open → select the android-app/ directory
```

Then inside Android Studio:

1. Let **Gradle sync** complete
2. Add your Groq API key to `android-app/local.properties`:
   ```
   GROQ_API_KEY=your_key_here
   ```
3. Connect an Android device or start an emulator (API level **26+** recommended)
4. Click **▶ Run** or press `Shift + F10`

---

### 4. Run the ML Server (if applicable)

```bash
cd ml-model
python model.py
```

> The ML server exposes a local endpoint that the Android app communicates with during development. For production builds, logic can be bundled directly.

---

## 📸 Screenshots

> _Add your app screenshots here_

| Home Screen | Stress Analytics | AI Chat |
|:-----------:|:----------------:|:-------:|
| `screenshot1.png` | `screenshot2.png` | `screenshot3.png` |

---

## 🤝 Contributing

Contributions are warmly welcomed! Here's how to get started:

```bash
# 1. Fork the repository
# 2. Create your feature branch
git checkout -b feature/amazing-feature

# 3. Commit your changes
git commit -m "feat: add amazing feature"

# 4. Push to the branch
git push origin feature/amazing-feature

# 5. Open a Pull Request
```

Please follow [Conventional Commits](https://www.conventionalcommits.org/) for commit messages.

---

## 📄 License

This project is licensed under the **MIT License** — see the [LICENSE](LICENSE) file for details.

---

## 🙏 Acknowledgements

- [Groq](https://groq.com) for blazing-fast LLM inference
- [Meta AI](https://ai.meta.com) for the LLaMA model family
- [MPAndroidChart](https://github.com/PhilJay/MPAndroidChart) for beautiful chart rendering
- Every contributor who makes SAHAYAK.ai better ❤️

---

<div align="center">

<img width="100%" src="https://capsule-render.vercel.app/api?type=waving&color=0:0f3460,50:16213e,100:1a1a2e&height=100&section=footer" alt="footer"/>

**Made with ❤️ to make mental wellness accessible for everyone**

⭐ *If SAHAYAK helped you, consider giving this repo a star!* ⭐

</div>
