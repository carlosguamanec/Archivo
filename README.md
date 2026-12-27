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

Research and architecture are ready for review. The first implementation milestone, after approval, is an Android proof of concept that authenticates through a supported integration, submits a test image, and validates the returned classification.

- [Research](RESEARCH.md) documents eligibility, evidence, costs, and remaining checks.
- [Architecture](ARCHITECTURE.md) describes the proposed Android app and inference path.
- [Plan](PLAN.md) defines milestones and acceptance criteria.
