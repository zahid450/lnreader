# LNReader (Android Native)

LNReader is a free and open-source light novel reader for Android, rewritten from the imported React Native repository into native **Kotlin** and **Jetpack Compose** with **Material 3**.

## Features

- **Library**: Offline Room SQLite database with categories (`Default`, `Local`, and custom user categories), search, pinning, sorting, status/download filters, and grid or list layouts.
- **EPUB & TXT Import**: Native `ZipInputStream` + `XmlPullParser` EPUB parser and plain-text chapter splitter using Android's zero-permission Storage Access Framework (`OpenDocument` and `VIEW` intents).
- **Browse & Global Search**: Live **Project Gutenberg** public-domain catalog via Gutendex API with search, genre filters, pagination, and chapter fetching.
- **Plugin Repositories**: Add, toggle, and delete LNReader `plugins.min.json` repository URLs and browse live repository manifests.
- **Updates & History**: Chronological chapter updates, reading history with progress bars, search, item removal, and clear-all confirmation.
- **Novel Details**: Blurred cover hero header, library membership toggle, category assignment, expandable synopsis, genres, chapter filters/sorting, bookmarks, and read/unread markers.
- **Reader**: Distraction-free immersive reader with rich HTML parsing, 6 reading color themes (Paper, Sepia, Sage, Slate, Dark, AMOLED), bundled literary & accessibility fonts (`Lora`, `Domine`, `PT Serif`, `Plus Jakarta Sans`, `Lato`, `Nunito`, `OpenDyslexic`), adjustable font size/line height/alignment, reading progress & time tracking, chapter drawer, and built-in Android **Text-to-Speech** controls.
- **Downloads & Statistics**: Offline chapter storage manager and reading statistics featuring a status donut chart, chapter progress bar, genre distribution bars, and most-read novels.
- **In-App WebView & Settings**: External source browsing, adaptive `NavigationBar` / `NavigationRail`, Light/Dark/AMOLED modes, and curated Material 3 color palettes (`LNReader Teal`, `Dynamic`, `Midnight Dusk`, `Lavender`, `Strawberry Daiquiri`, `Tako`).

## Notes & Limitations

- JavaScript scraping plugins from `lnreader-plugins` are not executed natively without a JS runtime; repository manifests can be fetched and inspected, and source websites can be opened in the in-app WebView.
- Cloud backup providers (Google Drive, WebDAV, S3) and external trackers (MAL, AniList, Kitsu) are omitted in this native port.

## License

MIT — see [LICENSE](./LICENSE).
