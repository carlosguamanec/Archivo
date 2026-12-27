# Implementation plan

## 0. Architecture review

The owner approved the MIT license and the Plus proof of concept after making the repository public. Test the direct subscription route first. Keep the private API route below as a fallback for a separate decision.

The approval covers the debug APK and live Plus test. Confirm the account and model’s actual access on the owner’s phone before proceeding to archive features.

**Acceptance criteria**

- The owner approves the architecture and selects an inference path.
- Record the target phone model and Android version, and use a synthetic screenshot with known title and artist for the first test.

## 1. Android image-classification proof of concept

Build a minimal debug APK with a bundled fixture, an image picker, and a result view. Use the documented OpenAI OAuth flow on the phone and require separate plan-use consent before calling Responses. Defer the archive, share receiver, and library UI until this proof works.

**Acceptance criteria**

- Build a debug APK with the pinned SDK and Gradle wrapper, preferably in Codex Cloud. Run host-side tests for request mapping, parsing and failure handling. If Cloud lacks prerequisites, record the exact blocker and verify the same build on the Mac.
- On the physical phone, complete browser sign-in. Sign-in without plan consent performs no inference, and the consented token carries the required grant.
- Submit the actual synthetic screenshot as an image. Receive a completed response that conforms to the strict schema, returns `music` and the expected track and artist, and shows the parsed fields on the device. Run a second image with missing evidence and verify the relevant entity field is null.
- Record success, observed latency, model, and API token use where available. Exercise refusal, malformed output, and quota errors with controlled test responses. For SIWC, verify browser return, session renewal and revocation on the phone. Keep credentials and real archive content out of fixtures, output logs, and GitHub.
- If strict image classification fails on the SIWC route, record the failed gate and return for a decision before moving to separately billed inference.

## 2. Local capture and storage

The owner confirmed the Plus proof of concept worked on their phone. The library build now implements local capture and optional background classification. Physical-device acceptance still covers the share flow, offline persistence, and returning to a categorized item.

Add the share entry point, note capture, Room, and image file storage. Connect the validated classification path as optional background enrichment.

**Acceptance criteria**

- Share a screenshot and another image from Android, a link from a browser, and plain text from a source app. Write a note in Archivo.
- Each valid capture is visible after an app restart. Original image bytes match the shared bytes and remain readable after the sender’s URI grant ends. Original shared text and links are preserved verbatim.
- Capture succeeds offline and with classification off. Enabling background classification requires consent. Connection failures preserve the entry, retries do not create duplicates, and a late result does not overwrite user edits.
- An unreadable or unsupported share reports a clear error without a broken library entry.

## 3. Library and personal-use validation

Add the single library screen, filtered search, original-content view, and title/category correction. Keep settings limited to classification controls and connection management.

**Acceptance criteria**

- One screen lists items newest first. Search finds titles, note text, URLs, and extracted entities. Category filters combine with search, and clearing filters restores the list.
- Opening an item shows its original content. Corrections persist after restart. Disconnecting inference keeps the local library usable.
- Test a small representative set of screenshots, links, text, and notes on the phone. Confirm cloud classification and local fallback are understandable, and record observed inference cost and latency before daily use.
