# 9. The Newspaper theme is a sheet of paper

## Status

Accepted — 0.9.12.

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
- Everything inside simply uses the page colour; no page paints a ground of its own.
- The column flow measures the remaining text once per column. A story is a few thousand
  characters over a handful of columns, so this is cheap, and it is cached against the text,
  the style, the column width and the heights.
- The furniture and the tail scroll within their own columns. They are not measured into the
  page the way the text is, and a clipped byline is worse than a column that scrolls.
- Everything that moves — the leaf, the stack slide — is read in the layer and draw phases, so
  no frame of it costs a recomposition.
