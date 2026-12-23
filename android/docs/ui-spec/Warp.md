# Warp.dc.html
| Element | Spec |
|---|---|
| Header | h56 pt16 px20; "WARP" 24/800; help button 44x44 r14 border surface icon 20 sw2 (ic_help) -> WarpStates |
| Status card | margin 8/20/0 r22 #0F2A22 border #1D5A44 padding 14/16 |
| Status head | gap 12; circle 48 #34D399, shield-check 26 sw2.2 #06241A; title Manrope 800 19/24 #A7F3D0; sub 13/18 #8FD0B5 "«WARP 1» · 162.159.192.1:2408" |
| Tiles | margin-top 12 gap 8, flex1 r12 #0B1F19 padding 7/10; label 11 #8FD0B5 (Handshake / Получено / Отправлено), value 14/600 #D1FAE5 |
| Configs card | margin 12/20/0 r20 padding 12/16/4/16; "Конфиги" 700 15; "Добавить" h36 padding 0 12 r12 #162036 #6CC0FF 13/600 |
| Config row | padding 10/0 gap 12 divider except last; radio 24 (20 + 2x2 border) r10, border 2 #34D399 + dot 10 / #4A5A7A; title 14/600; state 12 "Активен" #6EE7B7 / "Резерв" dim |
| Apps card | margin 12/20/0 r20 padding 12/16; "Приложения в туннеле" 700 15 + count 13/600 dim; row margin-top 10 space-between |
| Avatars | 46 outer (40 + 3 border #121A2B) r20, overlap -10, letter 15/700 |
| Pick button | h44 padding 0 16 border r14 #162036 14/600 "Выбрать" |
| Switch card | margin 12/20/0 r20 padding 4/16; rows min 56 gap 12, divider #1E2A44; toggle 48x28 |
