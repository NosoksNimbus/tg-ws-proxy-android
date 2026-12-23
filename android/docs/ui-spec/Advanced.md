# Advanced.dc.html -> SubScreens.kt AdvancedScreen (+ Parts.kt MonoInput/PoolStepper/BarMeter)
DetailHeader "Расширенные" 22. Cards mt 8 / 12 apart.
1. Card padding 4/16/14/16: switch row min56 "Запасные пути через Cloudflare" / "Включаются, если прямой путь закрыт"; label "Порт Cloudflare" 12 dim mb6; segmented Авто | 443 (TLS) | 80 (HTTP).
2. Card 14/16: title "Домены Cloudflare Worker" Manrope 700 15 | "2 живых" 12/600 #6EE7B7; code box mt8 r12 #0B1220 border #24324F pad 10/12 mono 13/20 #9AD2FF; hint mt8 12/17 dim; button mt10 h44 r14 pad 16 border, #162036 "Проверить домены" 14/600.
3. Card 14/16: "Пул соединений"; row mt8: left "Готовых соединений" 14/600 + hint 12/17 (padding-right 12), right buttons 44x44 r14 border #162036 "−" / "+" 20, value 30 wide Manrope 800 20, gap 6; bar mt12 h8 r4 #1B2740 fill #34D399; row mt6 12 dim "Готово 8 из 8" | "Попаданий 94% (312 из 332)".
4. Card 14/16: "IP дата-центров"; code box mt8; hint mt8 12/17.
Added (same style): "Отдельный профиль для Wi-Fi" switch row + second stepper "Wi-Fi" (pool_wifi) under the pool stats; first stepper is titled "Мобильная сеть" while profiles are on.
Dead / approximated: Cloudflare port segmented is not backed by the core (local state only); "N живых" shows only after a check with Worker lines; "Проверить домены" runs the connectivity check and opens it; "Готово n из n" = configured pool while running (core reports no ready count); hits = pool_hits/pool_total.
