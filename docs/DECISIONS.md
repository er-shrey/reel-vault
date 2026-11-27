# Decisions

The starting point was a ChatGPT-drafted PRD (native Android, dark-first,
local-only, Instagram reels for the MVP; auto categories, no AI, custom and
automatic collections, dedupe, no gallery import). These are the places the
build differs from it, or settles something it left open.

1. **Real video downloads, not just metadata.** The PRD assumed downloading
   might not be possible and planned around metadata-only. Tested on
   2026-11-27: a logged-out browser view of a public reel embeds the creator,
   caption, audio and a direct, complete MP4. So the app saves the video, and
   falls back to link + details only for reels that aren't public.
2. **"Desktop site" mode for the extraction WebView.** Instagram's mobile page
   loads reel data from its private API after load; the desktop page embeds it
   in the HTML. The WebView uses its own Chrome version with the desktop Linux
   platform string, which is what Chrome's "Desktop site" toggle sends. No
   crawler user agents, no login, no private endpoints.
3. **Rule-based categories, re-applied on every launch** to reels whose
   category you haven't set yourself, so better keyword lists fix old reels
   too. The classifier sits behind an interface, ready for an on-device model.
4. **No Hilt.** One module, a handful of singletons wired in `ReelVaultApp`.
   Room is kept (with an FTS4 `unicode61` index so Hindi and accented words
   search properly).
5. **One query type for every list.** Library, creator, tag, audio, collection
   and insight drill-downs are all a `ReelQuery`; tapping a reel opens the feed
   with that same query, so you scroll exactly the set you were looking at.
6. **Extras beyond the PRD's MVP:** "why did I save this?" note on the share
   card, double-tap favourite, Shuffle and Forgotten gems feed modes, same-audio
   grouping, Wi-Fi-only downloads, remove video but keep details, orphan file
   clean-up.
7. **Not built yet:** YouTube Shorts (links are recognised and politely
   refused), light theme, notifications when a background download finishes.
