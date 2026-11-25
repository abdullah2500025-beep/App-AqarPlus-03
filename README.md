<div align="center">
<img width="1200" height="475" alt="GHBanner" src="https://ai.google.dev/static/site-assets/images/share-ais-513315318.png" />
</div>

# Run and deploy your AI Studio app

This contains everything you need to run your app locally.

View your app in AI Studio: https://ai.studio/apps/1e384edb-8648-4003-a450-a989eaf14758

## Project Governance & Session Rules

- **Mandatory Pre-Work Rules:** Read [`PROJECT_RULES.md`](./PROJECT_RULES.md) before starting any development or audit session.
- **Permanent Governance & Handover:** See [`docs/project-governance/`](./docs/project-governance/DOC_INDEX.md), including [`MASTER_PROJECT_REFERENCE.md`](./docs/project-governance/MASTER_PROJECT_REFERENCE.md) and [`NEXT_SESSION_HANDOVER.md`](./docs/project-governance/NEXT_SESSION_HANDOVER.md).

## Run Locally

**Prerequisites:**  [Android Studio](https://developer.android.com/studio)


1. Open Android Studio
2. Select **Open** and choose the directory containing this project
3. Allow Android Studio to fix any incompatibilities as it imports the project.
4. Create a file named `.env` in the project directory and set `GEMINI_API_KEY` in that file to your Gemini API key (see `.env.example` for an example)
5. Remove this line from the app's `build.gradle.kts` file: `signingConfig = signingConfigs.getByName("debugConfig")`
6. Run the app on an emulator or physical device
7. If you have already published your app in AI Studio, please [request upload key reset](https://support.google.com/googleplay/android-developer/answer/9842756#zippy=%2Crequest-an-upload-key-reset) in Google Play Console.
