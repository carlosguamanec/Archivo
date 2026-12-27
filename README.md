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

The original Android proof of concept successfully classified a test screenshot with the owner’s ChatGPT Plus account. The current Android build adds the local library and works on Android 11 or later.

## Use the library

1. Open Archivo to browse the library. Tap **New note**, or use Android’s **Share → Archivo** when viewing a screenshot, image, link, or text.
2. To enable AI titles and categories, open **Settings**, connect ChatGPT if needed, choose an image-capable model, and enable **Automatically classify new captures**. A saved item can also be queued individually from its detail view.
3. Search the library or filter it by category. Tap an item to view its original content and edit the title or category.

Metadata, original text, and URLs live in a Room database in Archivo’s private Android storage. Original images are copied byte for byte into private files. The library saves offline. When classification is enabled, Archivo sends capture text or a resized image copy to OpenAI and saves the result on your phone. Android backup and device transfer are excluded for the archive. Uninstalling Archivo or clearing its app data deletes the local library.

Build from source with JDK 17 or later and Android SDK 35 installed.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

The APK is at `app/build/outputs/apk/debug/app-debug.apk`.

- [Research](RESEARCH.md) documents eligibility, evidence, costs, and remaining checks.
- [Architecture](ARCHITECTURE.md) describes the proposed Android app and inference path.
- [Plan](PLAN.md) defines milestones and acceptance criteria.
