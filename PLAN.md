# Implementation plan

## 0. Architecture review

Review the four planning documents. Confirm that the private repository stays the default and that the small separately billed inference test and one Worker are acceptable. If using only Plus is essential, confirm SIWC eligibility before attempting that route. Approval is required before app code, deployment, or paid inference.

**Acceptance criteria**

- The owner approves the architecture and selects an inference path.
- Record the target phone model and Android version, and use a synthetic screenshot with known title and artist for the first test.

## 1. Android image-classification proof of concept

Build a minimal debug APK with a test image picker or bundled fixture and a result view. For the proposed private route, pair the APK with one Worker using a user-provisioned token. The Worker authenticates to the OpenAI Responses API with its restricted project key. If SIWC has been confirmed instead, use the documented OpenAI OAuth flow on the phone and require the separate plan-use consent before calling Responses. Defer the archive, share receiver, and library UI until this proof works.

**Acceptance criteria**

- Build a debug APK with the pinned SDK and Gradle wrapper, preferably in Codex Cloud. Run host-side tests for request mapping, parsing and failure handling. If Cloud lacks prerequisites, record the exact blocker and verify the same build on the Mac.
- On the physical phone, complete the supported authentication for the selected route. For the Worker, an invalid pairing token returns an authorization error before inference. For SIWC, sign-in without plan consent performs no inference, and the consented token carries the required grant.
- Submit the actual synthetic screenshot as an image. Receive a completed response that conforms to the strict schema, returns `music` and the expected track and artist, and shows the parsed fields on the device. Run a second image with missing evidence and verify the relevant entity field is null.
- Record success, observed latency, model, and API token use where available. Exercise refusal, malformed output, and quota errors with controlled test responses. For SIWC, verify browser return, session renewal and revocation on the phone. Keep credentials and real archive content out of fixtures, output logs, and GitHub.
- If strict image classification fails on the SIWC route, record the failed gate and return for a decision before moving to separately billed inference.

## 2. Local capture and storage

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
