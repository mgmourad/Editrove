# 9. The Newspaper theme is a sheet of paper

## Status

Accepted — 0.9.12. Amended in 0.9.13: the lead photograph's span, where the broadsheet is
used, where its tools live, and the colour each sheet carries.

## Context

The Newspaper theme set every page like the Analysis & Opinion pages: ruled boxes, square
corners, newsprint colours. It looked like a newspaper's *typography* on an app's *surface*.
Two things gave it away. A story opened the way every other story opens — photograph first,
rounded, scrolled down a single column — and the page had no edges, so it read as a colour
rather than as a thing.

## Decision

**A story is made up the way a page is.** The headline leads and the photograph follows it
square-cut. On a wide screen the page runs sideways rather than down: the first column carries
the furniture a front page puts above its text — kicker, headline, standfirst, byline, summary
— and the story then runs down one column and on into the next. The lead photograph spans the
head of the first two columns; later pictures take the head of a column and are one column
wide. Never more than two: past that a picture stops being part of the page and becomes a
poster with words around it.

**Which of the two the lead gets is the photograph's decision, not the page's** (0.9.13). A
paper gives its lead two columns because the picture is worth the room; a picture without the
resolution for it is not, and blown up it goes soft. The file's own pixel width is measured
and compared with the width two columns would need; short of it, the lead takes one column.
Until the measurement is in, one — the width that can never be wrong.

**The broadsheet is for the whole screen** (0.9.13). In a split pane, half a screen wide, a
story set in columns comes out two or three at a time and has to be dragged sideways every few
paragraphs. There the story is still made up as a paper makes one — headline first, photograph
square-cut — but it scrolls, exactly as it does folded.

**The page's tools sit in the masthead bar, not at the head of the first column** (0.9.13).
Section, text size, love, share and save are the page's furniture, not the story's; across
from the way back is where a reader looks for them, and the headline then starts at the top of
the page.

This also applies to Analysis & Opinion whatever the theme, because that section was always a
newspaper in Editrove's clothes.

**Columns are measured, not estimated.** Compose has no column flow — a paragraph is laid out
in the box it is given and stops there. So the text is measured against each column's own
width and the room left in it, the last line that fits is found, and the rest is carried into
the next. A column with a picture at its head is given less room, and that is how a picture
pushes the text along instead of sitting on top of it. This is what a compositor did by hand
and there is no shortcut to it.

**The app is a leaf of newsprint lying on a darker surface.** Not only an open story: every
page. The ground shows down both long edges, the cut edge catches the light, and the page
curves away as it reaches them. Only the sides — a newspaper's top and bottom are not edges
you see.

The curve is drawn *over* the page, not behind it. The page bends away at each edge and
everything printed on it bends with it; drawn behind, the shading is hidden the moment
anything opaque is printed, and the page stays flat with two tidy bands beside it.

**The dark theme is lit, not shaded.** In daylight a page is known by the shadow it throws and
by darkening as it curves away. In a dark room there is no shadow to see — grey on near-black
says nothing — and what names it as paper is the light: a lamp rakes across the curve and
leaves a warm sheen a little way in from the cut edge, with the ground beyond darker than the
page. So the light theme darkens towards the edge and the dark theme brightens towards it. The
sheen is deliberately quiet; turned up it stops being a page catching a lamp and becomes a
stripe down the side of the screen.

**Pages turn like sheets in a pile.** A pager slides both pages together, which reads as one
wide sheet dragged past a window. A newspaper is a stack: the page you are on stays where it
is and the next comes across it, the higher-numbered sheet on top, casting a line of shadow
along its leading edge.

## Consequences

- The leaf is drawn once, at the top of the app. Nesting a second inside the first — the app's
  and then the reader's own — draws two edges down each side.
- Everything inside simply uses the page colour; no page paints a ground of its own — with
  one exception, added in 0.9.13: each sheet of the pager carries it. Held still and slid over
  one another, two transparent pages show through each other for the length of every turn.
- The column flow measures the remaining text once per column. A story is a few thousand
  characters over a handful of columns, so this is cheap, and it is cached against the text,
  the style, the column width and the heights.
- The furniture and the tail scroll within their own columns. They are not measured into the
  page the way the text is, and a clipped byline is worse than a column that scrolls.
- Everything that moves — the leaf, the stack slide — is read in the layer and draw phases, so
  no frame of it costs a recomposition.
