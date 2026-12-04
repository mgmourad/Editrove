<div align="center">

<img src=".github/readme/hero.webp" alt="Editrove — editorial judgment meets a trove of stories" width="100%">

<br>

[![Latest release](https://img.shields.io/github/v/release/mgmourad/Editrove?include_prereleases&label=release&color=FB3768&style=for-the-badge)](https://github.com/mgmourad/Editrove/releases)
[![License: AGPL-3.0](https://img.shields.io/badge/license-AGPL--3.0-6366F1?style=for-the-badge)](LICENSE)
[![Android 8+](https://img.shields.io/badge/Android-8.0%2B-34D399?style=for-the-badge&logo=android&logoColor=white)](#install)
[![Kotlin · Compose](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-0F172A?style=for-the-badge&logo=kotlin&logoColor=white)](#under-the-hood)

**No ads. No tracking. No accounts. No paywall dead ends.**

A fast, beautiful news reader for Android phones and foldables. It weaves Google News with
**117 hand-picked publisher feeds** and routes every story around its paywall.

[**Download the latest APK →**](https://github.com/mgmourad/Editrove/releases/latest) &nbsp;·&nbsp; [Features](#what-makes-it-different) &nbsp;·&nbsp; [Screenshots](#a-closer-look) &nbsp;·&nbsp; [Build](#build-it-yourself)

</div>

---

## What makes it different

<table>
<tr>
<td width="50%" valign="top">

### 🔓 Reads past paywalls
Every publisher is classified by its paywall. Open stories open directly; metered ones go
through a reader service (smry.ai, RemovePaywall, UnWall, Freedium); hard paywalls fall
back to **archive.today** or the **Wayback Machine**. If no readable copy exists, the
headline is greyed out and **locked**. If a service goes down, Editrove **falls back to the
next one** automatically.

</td>
<td width="50%" valign="top">

### 📰 An editor's front page
A Liquid Glass interface in **Black Glass** and **Editorial Paper**, with Newsreader
serif headlines. Each feed has a live ticker, a full-bleed cover story and a Bento grid. Stories
open in a reader with the publisher's standfirst, a drop cap, a pull quote and an
**on-device summary**.

</td>
</tr>
<tr>
<td valign="top">

### 🎧 A briefing that sounds like the news
Audio briefings play like a broadcast: an opening cue that sinks under the presenter, an
opening that fits the hour, the length and any breaking news, hand-offs that follow the
stories (related ones told together, local, national and world news introduced as such,
duplicate coverage named once), transition stings, and a sign-off as the outro music fades
in and plays out. Pick the **presenter** (Traditional anchor, Modern presenter, Correspondent
or Friendly host), in all five languages. Stories are fetched one ahead of the narrator, and
one the publisher won't give is read from another outlet, credited by name. Choose **Headlines**
(each headline and its subtitle), **Summaries** (plus the key points from the story's Summary
box) or **Full articles**, the number of stories, the voice and the speed, and schedule a **Morning, Afternoon and Evening briefing** that plays at the tap of a notification. A **floating
mini-player** follows you down the page.

</td>
<td valign="top">

### 📱 Built for foldables
A cover-screen layout with a floating nav pill and slide-up reader. When unfolded, choose **Split
view** (feed and story side by side) or **Full view**: a magazine-style canvas where
stories open as full pages. Swipe between Today, Discover, Audio and Saved.

</td>
</tr>
<tr>
<td valign="top">

### 🧭 Your edition, your topics
Any city in 18 countries drives your national and local topics, read live from Google News
in the right language. Hide and reorder topics, build your own from keywords or sources,
and add any RSS/Atom feed.

</td>
<td valign="top">

### 🔒 Private by design
No analytics, no ads, no accounts and no server of its own. Settings, saved stories
and notifications all live on your device. Updates arrive straight from GitHub Releases,
**checked against their published SHA-256** before they install.

</td>
</tr>
</table>

## A closer look

<p align="center"><b>On your phone</b> — Today · Reader · Audio · Editorial Paper</p>

<p align="center">
  <img src=".github/readme/today.webp" width="24%" alt="Today feed with cover story and live ticker">
  <img src=".github/readme/reader_body.webp" width="24%" alt="Reader with pull quote and drop cap">
  <img src=".github/readme/audio_pill.webp" width="24%" alt="Audio briefing with floating mini-player">
  <img src=".github/readme/light.webp" width="24%" alt="Editorial Paper light theme">
</p>

<p align="center"><b>Unfolded</b> — Full view, a magazine for your foldable or tablet</p>

<p align="center">
  <img src=".github/readme/full.webp" width="49%" alt="Full view magazine layout with lead story">
  <img src=".github/readme/reader.webp" width="49%" alt="Full-page reader with wide header photo">
</p>

<p align="center"><b>Split view</b> and <b>Editorial Paper</b> when unfolded</p>

<p align="center">
  <img src=".github/readme/split.webp" width="49%" alt="Split view: feed and story side by side">
  <img src=".github/readme/full_light.webp" width="49%" alt="Full view in the light theme">
</p>

<p align="center"><b>On your home screen</b> — the Daily Brief widget</p>

<p align="center">
  <img src=".github/readme/widgets.webp" width="50%" alt="Editrove widgets: Daily Brief player with chapter queue, Top Stories Bento, and the light theme">
</p>

<p align="center"><b>Out of your way</b> — what's new after each update · every setting in one place</p>

<p align="center">
  <img src=".github/readme/whatsnew.webp" width="24%" alt="What's new popup after an update">
  <img src=".github/readme/settings.webp" width="24%" alt="Settings">
</p>

## Everything it does

| | |
|---|---|
| **Topics** | Top Stories, Latest, AI, your country, your city, Business, Tech, International, Science, Entertainment, Sports, Politics, Finance, Lifestyle, plus your own keyword and source topics |
| **Sources** | 117 feeds, including the Washington Post, NBC, CBS, BBC, NPR, Axios, The Economist, The Atlantic, Bloomberg, WSJ, ESPN, MIT Technology Review, NASA and more. Each gets a fair share; 2 stories from one outlet in a row at most |
| **Paywall engine** | Per-publisher strategies with an editable rules list; archive checks with grey-out; a reader-service health check and fallback chain |
| **Reading** | In-app reader with adjustable text size (A− / A+, also in Appearance), on-device summary, narration, pull quotes and drop caps; the story's own photos and videos where the publisher placed them (tap a photo for full screen, videos play in place, YouTube and Vimeo open in their app); text from the publisher, then Wayback, then archive.today, with privacy notices and the next story on endless-scroll pages left out. A loading bar shows progress; after 12 seconds you can retry. A gold **Read from other outlets** button beside the source on every article (fetched only when tapped) shows the same story from other newsrooms, one swipeable tab per outlet with its logo, the most detailed first, each with its own photos, key points and a link to the source |
| **Widgets** | **The Editrove Daily Brief**: the app's Audio Briefing card on your home screen, in the app's own fonts, with play/pause, ±15 s, previous/next story, speed and a live waveform. **Top Stories** and **Topic of Choice** (the one topic you pick, with a refresh button) show photos, sections and bookmarks. They resize from 2×2 to an unfolded 6×3 |
| **Open anything** | Share a link from any app, select a URL and pick *Open in Editrove*, or paste one. It's routed and opened in the reader |
| **Smart curation** | An on-device editorial ranker: where editors placed a story, how many outlets cover it, freshness, source authority and section fit (hard news leads the front page), then de-duplicated and diversified. "Also covered by" shows who else is running a story, and an optional, local-only tuning favours outlets you save and like. Applies to every topic, Discover and the audio briefing |
| **Global editions** | Pick any of 27 countries and a city, or tap *Use my location* (approximate, once, on the phone). Each country suggests its own newsrooms (16 for Egypt, from Al-Ahram, Youm7 and the MENA news agency to Mada Masr), plus the shared outlets of its language area: Al Jazeera, Al Arabiya, Sky News Arabia, TRT Arabic, BBC Arabic and 24 more across the Arab world, and francophone, German- and Spanish-language groups. Stories more than a week old are left out. After you pick an edition (and its language, if offered), a window lists that country's newsrooms to add on purpose, one by one or all at once; the same list stays on the Edition page. A one-tap *Return to…* button undoes the last switch |
| **Languages** | Editrove in English, العربية (right-to-left), Français, Español and Deutsch, separate from the phone's language. Moving to an edition that reads in one of them offers to switch, in both languages. Topics then read news in that language, and the audio briefing's anchor script and voice follow it |
| **Live TV & radio** | A Live page with its own on-air look (deep ink at night, newsprint by day). 12 news channels play right in the app from the broadcasters' own streams: Al Jazeera, Al Arabiya, Sky News Arabia, DW, CBS News, Bloomberg, TRT and others. 14 more open their official YouTube live page, with nothing from YouTube embedded. News radio (BBC World Service, NPR, Monte Carlo Doualiya, franceinfo, Deutschlandfunk…) plus your country's stations and a search of the open Radio Browser directory. Radio keeps playing in the background with lock-screen controls; video goes full screen |
| **Analysis & Opinion** | A comment-pages section with its own look (warm charcoal and ochre at night, cream paper and oxblood by day). Columns from the opinion and analysis sections of the NYT, Guardian, Washington Post, The Atlantic, Foreign Affairs, Asharq Al-Awsat, Shorouk, Le Monde, El País, Süddeutsche and more. Follow writers by byline and newsrooms or commentators on Bluesky in a *Following* tab. Trending topics become tabs with opinion pieces and the public conversation from Bluesky and Mastodon |
| **Embedded posts** | Posts from X that a story embeds are shown under it as cards in Editrove's design, with the author's picture and the post's photos and videos (videos play in the card), read from X's public embed data (falling back to its official oEmbed with do-not-track); no X script runs in the app |
| **Market watch** | On the Business tab, a MARKETS bar with major indexes, yields, oil, gold, EUR/USD and Bitcoin; tap for a popup with prices, day ranges and sparklines (Yahoo Finance, may be delayed) |
| **Breaking news** | Optional heads-up alerts when newsrooms you pick (AP, Reuters, BBC, CNN and more) break a story, or when three or more outlets publish the same story within half an hour, counting every source you follow (built-in, local and the ones you added), not only the picked newsrooms. Only the picked newsrooms' own "BREAKING" labels count; any other story needs three or more outlets, and alerts are spaced out so they stay meaningful. Separate from topic alerts. Optional *real-time alerts* keep one connection open to Bluesky's public stream of every listed newsroom's posts (no server of ours, nothing about you sent) and alert within seconds, with a permanent notification while on |
| **Stay current** | The LIVE bar runs through the latest from all your topics (live coverage first, each topic in its own colour, right to left for Arabic) and can be swiped both ways. Opening the app or switching pages quietly refreshes anything older than a few minutes; background refresh every 15 minutes to 6 hours (your choice); pull to refresh; opt-in local notifications per topic, titled with the news source and grouped into one bundle so several updates arrive with a single sound. On the first run of every version Editrove shows what's new and checks that alerts can arrive (notifications allowed, battery optimisation off, and the maker's own launch manager on Huawei, Xiaomi, Oppo and Vivo) and offers the fix in one tap |
| **Sharing** | Every card and the reader have a share button that sends the headline first, then the publisher's own link (never a Google redirect) |
| **On-device feeds** | Built-in topics are built on your phone from live newsroom feeds and ranked on the device, so stories are minutes old. The published snapshot is only a first paint and a fallback |
| **Find any newspaper** | Settings › Sources: type a paper's name or website (Al-Ahram, youm7.com, The Verge). Editrove searches Feedly's public index, Google News and the sites themselves, checks every result live and adds it to the right tabs in one tap. No feed addresses needed. **Add sources by country**: pick a country (or Global) and a topic, and add several of its news media at once, each to the right tab. New topics suggest related keywords as you type, each keyword you add bringing more, plus the outlets that cover them most |
| **Built-in voices** | Phones without Google's speech engine (Huawei and others) get Editrove's own offline voices in English, French, Spanish and German (Arabic readers are pointed to Google's or the phone's own voice), downloaded once (~20 MB each) and run on the device with [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) (Apache 2.0) and Piper voices. Editrove registers them as an Android speech engine, so briefings and the reader use them automatically |
| **User guide & welcome tour** | Settings › User guide explains every feature with screenshots, in Editrove's language (English, Arabic, French, Spanish, German). A five-slide tour greets new installs and can be replayed from the guide |
| **Updates** | Checks GitHub Releases on launch, shows an in-app banner, optional automatic install, a "What's new" note and a full changelog in Settings |
| **Portability** | Export and import every setting as one JSON file, including backups from the original OpenWire web app |

## Install

1. Download **`Editrove-<version>.apk`** from the [latest release](https://github.com/mgmourad/Editrove/releases/latest).
2. Optionally verify it: the SHA-256 is listed in the release notes.
3. Open it and allow your browser or file manager to install apps.

From then on Editrove keeps itself current: **Settings › Updates & changelog** lets you
check manually or turn on automatic installs.

> Android 8.0+ · works on phones, foldables and tablets · no Google Play Services required

## Build it yourself

```bash
./gradlew assembleDebug        # debug APK
./gradlew test                 # 105 JVM unit tests (domain, data, ViewModels)
./gradlew lintDebug            # Android lint
./gradlew assembleRelease      # signed release (see below)
```

- **Release signing:** reads `signing/keystore.properties` or `~/.openwire/keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`). Nothing secret is committed.
- **Snapshot host:** `-Popenwire.dataUrl=https://…/` points the app at your own copy of the published feeds.
- **Store builds:** `-Popenwire.selfUpdate=false` removes self-updating (e.g. for F-Droid).

## Under the hood

Kotlin · Jetpack Compose · Material 3 · [Haze](https://github.com/chrisbanes/haze) (glass blur) ·
Room · OkHttp · kotlinx.serialization · Coil · Jsoup · WorkManager · on-device TextToSpeech.

```
app/            Compose UI, navigation, theme, updater, DI wiring
data/           Repositories, Room cache, feeds, settings, archive and image lookups
domain/         Pure Kotlin: paywall engine, feed weaver, topics, sources, codecs
notifications/  WorkManager background refresh + local notifications
```

See [`SPEC.md`](SPEC.md), [`ARCHITECTURE.md`](ARCHITECTURE.md), [`adr/`](adr/) and
[`CONTRIBUTING.md`](CONTRIBUTING.md) for the details, and [`SECURITY.md`](SECURITY.md) to report a
vulnerability.

## Credits

Editrove began as a fork of the original **OpenWire** web app by **Anson Lai**. Its paywall
engine, source catalog and feed pipeline are ported from that project and built on here. Typefaces:
Newsreader, Inter and JetBrains Mono, the optional reading fonts and the Arabic fonts (SIL Open Font License; licences in `licenses/fonts/`, sizes matched with `tools/fonts/normalize.py`). Briefing opening cues and the
transition sting are royalty-free music from [Fesliyan Studios](https://www.fesliyanstudios.com/royalty-free-music/downloads-c/breaking-news-intro-music/26) and [Pixabay](https://pixabay.com/music/) (cues 5–11).

The legacy web app (`index.html`, `css/`, `js/`) and the scheduled feed pipeline
(`sync_news.py`, GitHub Actions) remain in this repository. The pipeline publishes topic
snapshots the app uses only as a first paint and offline fallback; feeds are built on the device.

## License

Free software under the **GNU Affero General Public License v3.0**. See [`LICENSE`](LICENSE).
