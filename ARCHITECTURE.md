# Minimal architecture

## Decision

The owner made Archivo public, selected the MIT license, and approved the direct Sign in with ChatGPT proof of concept. The phone runs the documented open-source flow. The Worker described below is a fallback proposal if the live test finds a blocking issue. Adopting the paid route requires a separate decision.

The prototype uses a native Android Activity with platform controls. For the MVP, the proposed architecture is a single Kotlin Android app with Jetpack Compose, Room, and app-private files. Use one inference route that passes the phone acceptance test. The library functions in airplane mode and with cloud classification disabled. [Research and decision evidence](RESEARCH.md)

| Component | Responsibility |
| --- | --- |
| Android capture | Receive a single `ACTION_SEND` image or text share, or accept a note typed in the app. |
| Android storage | Keep metadata and text in Room and original image bytes in app-private files. |
| Android library | Show saved items by newest first, with search, a category filter, and access to the original. |
| Classification | Send only the selected capture fields to OpenAI Responses with the authorized ChatGPT plan grant. Validate the classification fields before applying them. |

## Capture and revisit

1. A share receiver accepts `image/*` or plain text from the Android Sharesheet. Validate the MIME type, content URI and readable stream. Handle bad or revoked shares without creating an entry. Copy a valid image into app-private storage while its temporary grant is available. Keep any supplied caption. For a text share, preserve the exact text and extract an HTTP(S) URL when one is present. Classify links using the shared URL and any accompanying title or excerpt. Many shares provide only a URL.
2. Create a local row with its source type, creation time, original text or URL, optional image path, and a provisional title. Stage and finish the image copy before inserting the row. Remove the staged file on failure and clean up unreferenced files after interrupted writes. Acknowledge a successful save after the local write. A note uses the same path starting with its text.
3. When cloud classification is enabled, queue a network-constrained WorkManager job keyed by entry ID. Send a resized derivative with metadata stripped for images. Preserve text that is needed for classification and bound input size. An explicit settings opt-in covers sending future captures and processing them in the background, with an option to disable and cancel pending work. A bounded retry handles transient failures. Auth, quota, refusal, and invalid-output cases leave the original available with a simple status and a user-triggered retry where appropriate.
4. Apply a validated result only if the entry still exists and the user has not replaced the generated fields. Serialize work for a given entry and guard the update in Room. Retrying updates the existing entry. It does not create another item. Search matches title, original text, URL, and extracted entities with ordinary Room queries. Start with substring matching and category filtering.

[Receive Android shares](https://developer.android.com/develop/ui/compose/sharing/receive) · [Room](https://developer.android.com/training/data-storage/room) · [WorkManager](https://developer.android.com/develop/background-work/background-tasks/persistent)

## Classification contract

| Field | Value |
| --- | --- |
| `title` | Short display title grounded in the capture. |
| `category` | One of `idea`, `music`, `movie_tv`, `article`, `topic`, `other`. |
| `subject` | Track, film, series, or topic name when supported by the input. Otherwise null. |
| `creator` | Artist or creator when supported by the input. Otherwise null. |

Require all four keys and allow null for the last two. Validate the enum, title, and string lengths before saving. A screenshot with an unmistakable song and artist should return both. Ambiguous captures should keep a descriptive title and null entity fields where evidence is missing. Treat the screenshot and share text as untrusted data. The request grants no tools, fetches no URLs, and can only return classification fields. Keep `sourceKind` independent of the category so a music screenshot still opens as an image.

Store classification state and generated fields on the entry row. There is no need for a separate entity catalog. Keep capture text and image files on the phone and configure Android backup rules to exclude the archive and credentials for the first release. Uninstalling the app can therefore remove the archive. Automatic cloud classification remains optional. With it off, use titles derived from note text, a link host, or a screenshot label and allow manual correction.

## Separately billed API fallback

Use a dedicated OpenAI project key stored as a Worker secret. The phone authenticates to the Worker over HTTPS with a revocable random pairing token provisioned once by the owner. The Worker holds the expected value as a secret. Android keeps the paired value in Keystore-backed local storage and excludes it from backup. The pairing token authorizes one classification endpoint. Keep the upstream OpenAI key exclusively in the Worker.

Reject unauthenticated requests before reading images. Bound the input, output, upstream timeout, and request rate. Fix the upstream model and schema in the Worker. Avoid storing or logging content, credentials, and upstream response bodies. Use ordinary status codes and surface inference limits and failed classifications in the app. If cloud classification is turned off, the archive stays usable with local capture and manual edits.

## Direct ChatGPT plan access

Use the documented direct OAuth route on the phone and retain the same classification contract. Keep sign-in optional for the library. Run a real image-and-schema test first. Use a system browser, the callback documented for the approved client type, and local token storage. Revoke access when disconnected and preserve the saved library. Plan usage and its background processing authorization are separate from app pairing. An exhausted allowance leaves the entry saved and never silently switches it to paid API billing. [OAuth verification details](RESEARCH.md#2-android-authentication-and-token-management)
