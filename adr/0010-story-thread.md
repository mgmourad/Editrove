# 10. What follows a story

## Status

Accepted — 0.9.13.

## Context

A story ended at its last paragraph and a link back to the publisher. Everything the app knew
about the story's surroundings — that eight other newsrooms had run it, that the newsroom had
filed a follow-up an hour ago, that three neighbouring stories were sitting in another topic —
was either thrown away or never asked for. The reader's only way on was back to the feed.

Three different questions are worth answering at the foot of a page, and they are genuinely
different: *who else ran this*, *what else is near this*, and *what has happened since*.

## Decision

**Three departments, not one list.** Other Story Outlets, Related Stories and Story Updates.
A single "more like this" rail would have been less work and would have answered none of the
three: the shape of each section is what says which question it answers. The outlets are a
list of newsrooms, the related stories a list of headlines, and the updates a line of time
with the clock in the margin, because *when* is the whole point of that one.

**Story Updates means "since this report", not "about this story".** Anything filed later than
the article being read, in the order it was filed, the article's own newsroom included — a
follow-up of its own is still an update. Without the cut it would have been the first section
again under a different heading. When nothing has been filed since, there is no section.

**One search answers all three.** Google News is asked once about the headline's distinctive
words; the results are sorted by two questions — is this the same story (the same headline
test the other-outlets reader uses), and is it newer than the report being read. Nothing
beyond the search is fetched: these are headlines to glance down, not articles to open, and
reading a dozen pages to print a dozen lines would cost the reader a minute for nothing.

**The search runs after the article, never before it.** The page the reader asked for is never
made to wait behind the page they might ask for. The answer is cached by headline, so going
back to a story costs nothing.

**Related Stories comes from the reader's own feeds first.** Every story the app has fetched is
already in memory with its picture, its outlet and its time; asking a search engine what is
related to a story the reader is holding would mean a round trip to be told about stories we
could not then illustrate. `RelatedStories` scores headline overlap against every loaded feed
and cuts the top of the range as well as the bottom: a near-identical headline is the same
story from another newsroom, and that belongs in the first section. No newsroom may take more
than two of the places, or six headlines read as one newsroom's index.

## Consequences

- One extra HTTP request per story opened, after the article, cached per headline for the life
  of the process. No key, no account, nothing sent but the headline's words.
- Social platforms are filtered out of the results: a post about a story is not a report of it,
  and those arrive with the newsroom's name inside the headline and nowhere to go but a login.
- A headline in the thread opens in Editrove's own reader, through the paywall router, on
  whatever surface the reader is already on — the pane swaps, the sheet swaps, the full page
  swaps. Nothing new is put over anything.
- The sections are a `ColumnScope` block at the end of the article body, so every reading
  surface gets them for free: the cover sheet, the split pane, the full page, and the tail
  column of the broadsheet.
- Google News gives no pictures, so an outlet's mark carries those lines; the related stories
  drawn from the feeds carry their own thumbnails. The sections are designed to read well with
  no pictures at all rather than to look broken without them.
