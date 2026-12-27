# Archivo

Archivo is a personal Android archive for ideas, screenshots, recommendations, links, and things to explore later. Share something from another app or write a note. Archivo saves the original, suggests a title and category, and puts it in a searchable library.

For example, share a screenshot of a post recommending a song. Archivo keeps the screenshot and, when the evidence is clear, labels the entry Music and records the track and artist.

## MVP

- Capture screenshots, single images, links, and text from Android’s share menu.
- Write a note directly in Archivo.
- Save immediately and classify after capture. Offline saves and classification failures still leave a usable entry.
- Preserve original image bytes, shared text, and URLs on the phone.
- Revisit everything in one library with search and category filters. Open the original and correct the generated title or category when needed.

Archivo is for one person on one Android phone. Sync, sharing with other people, article scraping, media playback, and accounts for the library are outside the MVP.

## Status

The MIT-licensed Android proof of concept uses OpenAI’s documented open-source Sign in with ChatGPT flow. It requires Android 11 or later. It runs directly on the phone and asks for separate permission to use your ChatGPT plan. Your account’s live image-and-schema test is still required.

## Test the Plus connection

1. Install the debug APK, open Archivo, and tap **Sign in with ChatGPT**. Use your Plus account and approve ChatGPT plan usage in the browser. Return to Archivo when instructed.
2. Tap **Load ChatGPT models**, then select an image-capable model. Keep the included fictional screenshot selected.
3. Tap **Classify image**. A successful test produces the `music` category, the track **Paper Satellites**, and the artist **The Lantern Maps**. Take a note of the model selected and any displayed error if the request does not complete.
4. To test a different image, choose it in Archivo and review the preview before sending it. Tap **Disconnect this session** to clear the session and request revocation.

Build from source with JDK 17 or later and Android SDK 35 installed.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

The APK is at `app/build/outputs/apk/debug/app-debug.apk`.

- [Research](RESEARCH.md) documents eligibility, evidence, costs, and remaining checks.
- [Architecture](ARCHITECTURE.md) describes the proposed Android app and inference path.
- [Plan](PLAN.md) defines milestones and acceptance criteria.
