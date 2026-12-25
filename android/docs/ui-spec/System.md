# System.dc.html -> SubScreens.kt SystemScreen
DetailHeader "Система" 22.
1. Card 4/16, rows min60 gap12 border-bottom #1E2A44, subtitle 12/17 dim: "Не давать телефону засыпать", "Автозапуск", "Подробный журнал" + toggles. Added 4th row "Тихая самопроверка" (same style).
2. Card 14/16 "Работа в фоне": dot 10 + text 13/18 (#E5C98E warn, #B7C6DD ok) gap10 mt10; button mt10 h44 r14 #F5B84A text #2A1D04 14/600 "Отключить оптимизацию батареи" (hidden when already disabled, dot turns #34D399); dot row mt12 "Уведомления разрешены".
3. Card 14/16 "Экономия батареи": hint 12/17 mt2; segmented mt10 Авто|Вкл|Выкл; status 12 dim mt8.
(The concept's "Быстрая плитка" card is not implemented: the tile was removed on request.)
Added at bottom (list-row style, card 4/16, rows min52): "Очистить историю" (clearCheckHistory), "Сбросить счётчики" (resetTraffic).
