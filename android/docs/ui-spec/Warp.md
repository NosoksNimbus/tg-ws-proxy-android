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
| App icons | the real launcher icons, 40, gap 8, as many as fit, then "+N" (the concept draws letter avatars; they remain the fallback) |
| Pick button | h44 padding 0 16 border r14 #162036 14/600 "Выбрать" |
| Switch card | margin 12/20/0 r20 padding 4/16; rows min 56 gap 12, divider #1E2A44; toggle 48x28 |

## Merged WARP tab (replaces the concept's "Сеть" tab, on request)
The bottom bar has three items: Главная, WARP, Настройки. Network.dc.html is not a screen of its own.
Order, 12 between cards:
1. Header "WARP" + network badge (mobile #1E1636/#C4B5FD, Wi-Fi #10243F/#9AD2FF) + help button.
2. Status hero: state colours of the status card above, r24, padding 16, centred 64 circle, title 22/28, sub 13/18, tiles when up, then the main button: "Включить WARP" (primary) / "Выключить WARP" (secondary). It sets both switches below (Wi-Fi only if the phone is on Wi-Fi or it was on before). A bad last check is mentioned in the hero's sub line; there is no separate suggestion card.
3. Configs card. 4. Apps card. 5. Switch card.
6. "Связь" (16 above): title Manrope 700 15; route line (8dp dot + 13/18, optional 12 dim body); two equal-height tiles r20 padding 12, gap 8: connection check ("2 из 3", time, button "Проверить" h40; tap opens Check) and traffic today (week total below; tap opens Traffic).
Home "Подробнее" opens the Check screen.
