# Main.dc.html (proxy running) - 390x844, bg #0B1220, Inter, text #E8EEF8
| Element | Spec |
|---|---|
| Header | h56, padding 16/20/0/20, space-between, center |
| Logo tile | 32x32 r10 #3AA6FF; plane icon 18, stroke 2.2 #06101F (ic_app_logo) |
| Name | "TG WS Proxy" Manrope 700 17, gap 10 from logo |
| Menu btn | 44x44 r14 border 1 #24324F bg #121A2B, 3 dots icon 20 (r1.8) |
| Hero | column centered, margin-top 8 |
| Orb | 190x190; svg 220 viewBox: r98 stroke10 track #1B2740, arc #34D399 round cap dash 616 offset 46 from -90deg; disc 120 at inset 35, bg #121A2B border 1 #24324F, power icon 48 stroke 2 #34D399 |
| Pill | margin-top 12, padding 5/12, r999, gap 8, bg #0F2A22 text #6EE7B7 13/600, dot 8 #34D399 |
| Title | margin-top 8 Manrope 800 26/32 "Telegram под защитой" |
| Sub | margin-top 4, 14/20 #8FA1BC "Напрямую по WebSocket · 38 мс до DC2" |
| Stat cards | row margin-top 16, padding 0 20, gap 12; each flex1 bg #121A2B border r18 padding 12/14 |
| Stat label | 12 #8FA1BC, icon 14 stroke 2.4 (#3AA6FF down / #A78BFA up), gap 6 |
| Stat value | margin-top 4 Manrope 700 21 |
| Spark | margin-top 4, h18, viewBox 120x18 none, stroke 2 round |
| Route card | margin 12/20/0, bg #121A2B border r20 padding 14/16 |
| Route title | "Маршрут" Manrope 700 15; link "Подробнее" 13/600 #6CC0FF |
| Diagram | margin-top 12; Telegram 68x36 r12 #162036 12/600; mid flex1 padding 0/6 gap3: label 11/600 #6EE7B7, bar h3 r2 #34D399; DC2 56x36 |
| DC tiles | margin-top 12 gap 8, flex1 r12 padding 6/8 11/15; green #0F2A22/#6EE7B7, amber #2E2410/#F5C86B; line 2 weight 600 |
| Buttons | margin-top 12 padding 0 20 gap 10; primary flex1 h52 r16 #3AA6FF text #06101F Inter 15/600; copy icon button 52x52 r16 border #24324F bg #162036 icon 22 (the concept also draws a share button; removed on request) |
| Nav | left/right/bottom 16, h64, r24, bg #121A2B border 1, padding 6, gap 4; item r18 icon 22 + label 11/600 gap 2; active bg #1B2A47 #6CC0FF, else #8FA1BC |

## Home does not scroll
Header and button row are fixed; the orb (up to 190, compact 170) takes the remaining height, so shortage shrinks it and never clips the buttons. Bottom reserve 88 + navigation inset. Compact when height / font scale < 545: header 48, title 22/28, stat cards one line without sparklines, route card without the diagram (route name in the title row). DC tiles are one row, at most 4 (3 when narrower than 320 inside the margins), then "+N"; tile = "DC2 WS" / "45 мс".
