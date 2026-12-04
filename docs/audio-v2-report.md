# Editrove Audio Experience v2: implementation report

Branch `feat/audio-v2` (based on `master`; rebase onto `fix/0.9.9.1` before release, overlaps are small: `Reader.kt`, `SettingsRepository.kt`). Date: 2026-12-03.

## A. Architecture findings

**Before.** All wording lived in `domain/engine/BriefingScript.kt`, chosen from phrase lists by a seed that changed every minute. `ui/home/Audio.kt` (`BriefingPlayer`) built segments as plain strings split on U+2029, spoke each line with a fixed 450 ms gap, one voice per briefing, rate = the user's speed. Story-card narration (`StoryNarrator`) and the Reader card (a separate thin `Narrator` TTS wrapper in `Reader.kt`) each assembled their own text; "From …" came from app-language string resources. Nothing was persisted or cached. Summaries came from `Summarizer` (extractive). **There is no generative on-device model in Editrove**, so the editorial layer works entirely without one.

**Reused:** `BriefingPlayer` (playback, music bed, stings, reserve replacement, media session, background services), `StoryNarrator` (word-range progress, pause/resume, background service), `BriefingPlan` (merging, ordering, `relatedToPrevious`, breaking/developing labels), `Summarizer`, `ArticleTextExtractor`, `VoiceSetup`, the settings screen.

**Changed:** `BriefingScript` (rewritten editorial rules, same entry points `intro`/`outro` kept for Settings and setup), `BriefingPlayer` (segments, per-segment voice and delivery, persisted script), `StoryNarrator` (shared narration builder, Reader mode), `Reader.kt` (its own TTS wrapper removed; the card uses the app-wide narrator), `BriefingPrefs` (+`voices` per language, +`language`), `SettingsRepository`/`SettingsCodec` (stored and exported with defaults, so older settings load unchanged), `Summarizer` (splits Arabic sentences).

**New (`domain/audio`, pure Kotlin):** `AudioScript.kt` (`SegmentType`, `Pause`, `SpeechSegment`, `AudioBriefingScript`, `Delivery`, `ContentClass`), `ArabicNumbers.kt`, `SpeechText.kt` (normalisation for the ear), `AudioSummary.kt` (cached audio summaries), `ArticleNarration.kt` (speaker + Reader), `Utterances.kt` (segments → engine utterances, shared by both players). `data/local/BriefingScriptStore.kt` persists the last script.

## B. Editorial changes

- **Presenters** (rates in D):
  - **Anchor** opens with a greeting, then the date and the programme line in one sentence: "Good evening. It's Thursday, December 3, and this is your Top Stories briefing from Editrove. Here are the top ten headlines." Its first story is introduced with a sentence of its own ("We begin with our top story."), it credits with "X reports.", and it closes with "That report from X."
  - **Modern** has no greeting and opens briskly ("Here's what you need to know right now. This is your Top Stories briefing from Editrove, with ten stories and the key details."). Its lead-ins join the headline ("First up, …", "Next, …"), its credit is "That's from X.", and it has no closing credit after full articles.
  - **Correspondent** gives a minimal opening ("Here are today's key developments. Top Stories: …"). It never uses a first-story line or ordinary lead-ins, only "Breaking news." and "Finally,". It always attributes ("According to X."), even when the outlet repeats.
  - **Friendly Host** greets, and then uses a section-aware first line where the section is known ("Let's start with the economy."). It credits with "X has the story." and adds a time-of-day farewell.
- **Openings and sign-offs:** each presenter has one sign-off, a breaking-news pointer only when a labelled breaking story was read, and a farewell only for the Anchor and Host, and only where the time of day makes one natural. Tests check that "thank" is never said twice.
- **Transitions:** these are deterministic. Every story gets a relation: FIRST_STORY, BREAKING_NEWS, RELATED_UPDATE, NEW_GEOGRAPHY, NEW_SECTION, SAME_TOPIC, FINAL_STORY or DEFAULT.
  - "Related" also needs the same section, when known.
  - SAME_TOPIC gets no transition.
  - DEFAULT gets a lead-in only every other time, and never from the Correspondent.
  - The same words are never used twice running.
  - The phrase variant comes from the briefing's own identity (a hash of its story IDs, language, presenter and length), not the clock. FOLLOW_UP and CONTRASTING_DEVELOPMENT are not used, because nothing in the data supports them reliably.
- **Summaries:** each story is one report: the deck when it adds to the headline, then up to two key points that add to both.
  - Teasers ("Here's what you need to know", questions, sign-up prompts) are dropped.
  - Quotations with no speaker named are dropped.
  - Each summary is capped at 80 words.
  - Short articles get 2 sentences and long ones 3.
  - The old "Here's what we know." bridge and the deck-then-same-points repetition are gone.
- **Content classes** (FULL / PARTIAL / RSS_ONLY / INSUFFICIENT):
  - A partial text is announced as an excerpt, along with where it ends.
  - A feed description is never presented as the article ("Only a short summary of this story is available.").
  - A headline-only story gets its headline and credit.
- **Attribution:**
  - An outlet name has its page-title tagline removed ("ABC News - Breaking News, Latest…" → "ABC News").
  - Text read from another outlet is credited "As reported by X."
  - In Headlines, a repeated outlet isn't named again.
  - "Also covered by" is said only for breaking or developing stories ("Other outlets, including …, are also reporting this.").
- **Spoken headline:** the newsroom's label ("BREAKING:", «عاجل:») and a trailing " - Outlet" naming the story's own source are removed. Nothing else changes. Displayed headlines are untouched.

## C. English and Arabic

- **Arabic is written as Arabic.** It has its own openings (for example «إليكم آخر التطورات.», «هناك الكثير مما يحدث اليوم. فلنلقِ نظرة.»), closes («بهذا نصل إلى ختام موجز المساء. شكراً لحسن استماعكم.»), lead-ins and preposition-based attribution («بحسب»، «نقلاً عن»; no verb gender to get wrong).
  - There's no weekend line in Arabic, because the weekend falls on different days by country.
  - صباح/مساء follow Arabic usage, and «تصبحون على خير» is used at night.
  - The date is said as «اليوم الخميس، الثالث من ديسمبر».
- **Spoken topic:** built-in topics have spoken names per language («نشرة الأخبار الدولية», not «نشرة دولي»). A custom tab in the other script is not named, which avoids «نشرة My Feed».
- **Numbers:** `ArabicNumbers` handles counted nouns with agreement for 1, 2, 3–10, 11–19, 20–99, hundreds, thousands, millions, billions and trillions (gender polarity included). It also does decimals («ثلاثة فاصل خمسة»), percentages, ordinals (الأول … الحادي والثلاثون), Eastern digits, and genitive after prepositions and iḍāfa nouns («بنسبة عشرين في المئة», «بقيمة اثنين فاصل أربعة مليار دولار»). Briefing counts are always words, never a digit template («وفيها اثنا عشر عنواناً»).
- **Pronunciation:** brand and outlet names that voices spell letter by letter are given in Arabic letters for speech only (Editrove → إيديتروف, BBC News → بي بي سي نيوز, NATO → الناتو, …). Display text is never changed.
- **English:** abbreviations no longer split sentences (U.S., Mr., D.C., lone initials such as "R. Brad Finstad"). Datelines ("SEOUL:", "WASHINGTON (Reuters) -") are removed, and so are URLs, e-mail addresses and credits. Percentages and amounts that end a phrase are reordered ("2.4 billion dollars"). Amounts used as adjectives ("$2.4 billion transit plan") are left to the engine, which reads them correctly. "3.05am" is read as a time.
- **Language choice:**
  - A new **Briefing language** setting offers Automatic (the old behaviour), English, العربية, Français, Español and Deutsch.
  - Each story is read in its own language, decided by the script of its headline, deck and opening. An Arabic story in an English briefing is read by the Arabic voice, while the presenter speaks English.
  - "From …" is said in the article's language.
  - Voices are kept per language: choosing an Arabic voice keeps the English one, and the older single `voice` is migrated by its language.
- **Limitations:** the Arabic grammar covers the constructions the scripts use and common money and percentage patterns. Digits inside Arabic article text ("12 قتيلاً") are left to the engine, because their case depends on syntax the app cannot parse. There are no diacritics yet.

## D. Text-to-speech

- **Voices:** there's no hardcoded availability. `BriefingVoices.resolve` uses the listener's choice for that language while it is still installed, else the best installed voice (on-device first), else the engine's default for the language. Engine choice (Google, Editrove's own voice, phone default) is unchanged.
- **Delivery:** these are relative to the listener's speed.

  | Presenter | Rate |
  |---|---|
  | Anchor | 0.96 |
  | Modern | 1.01 |
  | Correspondent | 0.98 |
  | Host | 0.98 |
  | Single article | 0.98 |

  Arabic is ×0.95 (Google's Arabic voices run faster). Pitch is 1.0 throughout, and nothing is random.
- **Pauses:** SHORT 200, SENTENCE 320, PARAGRAPH 480, STORY 700 and SECTION 850 ms are the gaps a listener should hear.
  - Measured on the Fold, Google's voice already leaves about 0.6 s between utterances. My first build therefore produced about 1.0 s sentence gaps and 1.4 s story gaps.
  - `Utterances` now merges short same-language lines into one utterance and subtracts the engine gap.
  - On the phone, the Arabic article then measured 0.35–0.64 s gaps.
  - Silences are made with `playSilentUtterance`, not SSML.
- **Playback** (verified on the phone):
  - Media-key pause and resume work; resume restarts the current utterance, which is a few short sentences.
  - The Reader card now shares the app-wide narrator, so it gets pause/resume, background play and lock-screen controls, and it keeps playing after the Reader closes, like the speaker button.
  - Utterance IDs stay session-scoped as before.
  - A replay of the same briefing within 3 h reads the stored script word for word (log: `replaying script 3e4df39f`). A different story set makes a new script.

## E. AI integration

There is no generative model, so nothing generates text and there is no prompt to validate. `AudioSummary` selects from the article's own sentences, and uses the Reader's `combinedPoints` when present. It reruns `Summarizer` at most once per article, with results cached in memory (LRU, 200 entries) by article ID, content hash, language, content class and `VERSION`. Empty, short or malformed material leads to fewer sentences, never invented ones. Nothing controls app behaviour.

## F. Testing

- **Unit tests** (`./gradlew test`, all passing): the domain suite has 220+ tests, including `BriefingScriptTest` (rewritten, 25 cases) and `AudioTest.kt`. They cover:
  - 1, 2 and many stories; breaking and developing; related and unrelated stories; missing body; RSS-only; duplicate headline and deck; missing source; another outlet; malformed or empty material; short and long articles.
  - Arabic agreement (singular, dual, plural, 11+, feminine), currency, percentages, decimals, ordinals, Eastern digits, case after prepositions, outlet names, topic labels, openings and closes.
  - Normalisation, utterance building, pause and delivery ranges, script serialisation, and settings round-trip.
- **Listening corpus:** `ListeningCorpusTest` writes `docs/audio-listening-corpus.md`, with every presenter × length in EN and AR exactly as the engine receives it.
- **Lint:** `./gradlew lintRelease` reports 0 errors. Its warnings in files I touched are on pre-existing lines.
- **On the phone** (Galaxy Z Fold, release build, Google TTS):
  - English: Modern/Summaries (the owner's), Anchor/Headlines, Correspondent/Full, Host/Summaries.
  - Arabic presenter: Anchor/Summaries, Modern/Headlines, Correspondent/Full, Host/Summaries.
  - Story-card speaker (English) with pause and resume; the Reader card in English and in Arabic (BBC Arabic).
  - Each run was checked from the utterance log; four runs were also recorded through scrcpy and their silences measured with ffmpeg.
  - Bugs found on the phone and fixed:
    - "with ten stories, with the key details"
    - a sentence split at an initial
    - a bare quote read as a summary point
    - a site tagline in a credit
    - a dateline read aloud
    - doubled pauses
    - a shared Arabic article read by the English voice without its headline
    - «من بي بي سي News»
    - «أولاً،» spoken on its own before an English headline
- **Still needed: human listening.** I could only check timing, language and content from logs and recordings, not naturalness, pronunciation quality or listening fatigue. Please listen in both languages on the installed voices. The phone's stories were English, so an Arabic briefing of Arabic stories has been tested only by unit tests and the corpus; the presenter's Arabic voice was heard working with English stories.

## G. Remaining limitations

1. **Settings on the phone may have lost two 0.9.9-only values.**
   - Master is at 0.9.7. The test build I installed (with versionCode raised to 30 locally, uncommitted) didn't know 0.9.9's `sourceTopics` and split-view settings (divider positions, direction, swap).
   - Each briefing-setting change rewrote the settings record without them. If the owner had moved sources between topics or adjusted the split divider, those choices are back to defaults.
   - The phone is back on the original 0.9.9 APK (taken from the review worktree's build). Presenter (Modern), length (Summaries), speed, count and language (Automatic) are as they were.
   - Future test builds should be based on the released branch.
2. When a story can't be read in Summaries or Full, the existing replacement logic can leave up to 12 s of silence per attempt while it fetches a stand-in (about 29 s seen once). This is unchanged from before.
3. The briefing opening was once logged as spoken twice (Arabic Correspondent). It didn't reproduce in a second run, and I don't know the cause. The second utterance would have replaced the first, not overlapped it.
4. On the settings screen, the «العربية» language chip sits slightly taller than the others (the font's line height).
5. Resume restarts the current utterance (up to about 320 characters), not the exact word.
6. The silence calibration (0.6 s) was measured on Google's on-device voices on this phone. Other engines may sound slightly tighter or looser.
7. FR, ES and DE follow the same structure, but their wording is adapted from the old tables and hasn't been reviewed by a native speaker.
