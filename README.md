# ReelVault

Save Instagram reels to your phone and keep them organised: share a reel from
Instagram to ReelVault and it downloads the video, the creator, caption,
hashtags and audio, then files it by creator, category and your own collections.
Everything stays on the phone. No account, no server, no tracking.

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/feed.jpg" width="240" alt="Feed"><br><sub>Feed of saved reels</sub></td>
    <td align="center"><img src="docs/screenshots/share.jpg" width="240" alt="Share card"><br><sub>Share from Instagram</sub></td>
    <td align="center"><img src="docs/screenshots/library.jpg" width="240" alt="Library"><br><sub>Library and search</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/creator.jpg" width="240" alt="Creator page"><br><sub>Reels by creator</sub></td>
    <td align="center"><img src="docs/screenshots/collections.jpg" width="240" alt="Collections"><br><sub>Collections and categories</sub></td>
    <td align="center"><img src="docs/screenshots/insights.jpg" width="240" alt="Insights"><br><sub>Insights</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/details.jpg" width="240" alt="Reel details"><br><sub>Reel details</sub></td>
    <td></td>
    <td></td>
  </tr>
</table>

## What it does

- **Share to save.** Instagram → Share → *Save to ReelVault*. A small card shows
  progress; add a "why did I save this?" note or drop it in a collection. The
  download keeps going after you close the card.
- **Reels-style feed** of your saved videos, played from local files: swipe,
  tap to pause, double-tap to favourite, mute, notes, share the original link,
  open in Instagram. Modes: Latest, Shuffle, Favorites, Forgotten gems.
- **Library**: grid or list, full-text search (captions, creators, hashtags,
  audio, notes, your tags), sort, and filters (favourites, on phone, link only,
  category).
- **Creators**: everyone you've saved from, with their reels, top hashtags and a
  play-all feed.
- **Collections**: your own (a reel can be in many) plus automatic categories.
- **Insights**: totals, storage, top categories, creators and hashtags, reels
  that share the same audio, recently saved, most watched, forgotten gems.
- **Duplicates** are detected; sharing a saved reel again just opens it (and
  retries if the download never finished).
- **Backup & export**: zip backup (optionally with videos), restore/merge,
  JSON and CSV export, all through files you choose.

## How saving works

ReelVault opens the reel's public page in a hidden WebView, the way a browser
with no Instagram login sees it, in "desktop site" mode, and reads the data
that page includes for logged-out visitors. It never asks for your Instagram
login, stores no Instagram cookies of yours, and uses no private API.

If a reel isn't public (private account, removed, login wall), ReelVault still
keeps the link and whatever details were visible, and shows *Open in
Instagram*. You can retry from the reel's details later.

## Install

Download the APK from [Releases](https://github.com/er-shrey/reel-vault/releases)
and open it on your phone (Android 11+). Allow installs from your browser or
file manager when asked.

## Build

```bash
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

The release APK lands in `app/build/outputs/apk/release/`. Kotlin, Jetpack
Compose, Room (FTS4 search), Media3, WorkManager, Coil.

See [docs/DECISIONS.md](docs/DECISIONS.md) for how this differs from the
original PRD and why.
