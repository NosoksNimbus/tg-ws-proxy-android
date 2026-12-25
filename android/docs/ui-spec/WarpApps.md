# WarpApps.dc.html (full screen)
| Element | Spec |
|---|---|
| Header | as Check, title 20/800, "Выбрано N" 13/600 #6CC0FF |
| Search | padding 8/20/0; h48 border-box padding 0 14 r14 #121A2B border; icon 18 sw2.2 dim, gap 10; input 14 Inter, placeholder "Поиск приложения" |
| Chips | margin-top 10 gap 8; h40 r12 13/600; on #1B2A47/#6CC0FF padding 14; off border #24324F dim; Telegram, YouTube, Сбросить |
| List card | margin 12/20/0 r20 padding 2/16; rows min 60 gap 12 divider except last |
| Avatar | 36 circle letter 15/700 (palette per app) |
| Texts | title 14/600, package 11 dim |
| Checkbox | 24 r7: on #3AA6FF + check 14 sw3.4 #06101F; off border 2 #4A5A7A |
| Done | absolute l/r/bottom 20, h52 r16 #3AA6FF 15/600 "Готово" |
Rows show the real launcher icon (36, ui/AppIcon.kt) instead of the letter circle; the letter is only the fallback.
