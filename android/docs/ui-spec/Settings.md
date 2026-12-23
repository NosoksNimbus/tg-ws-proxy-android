# Settings.dc.html -> ui/SettingsScreen.kt
Page: 390 wide, bg #0B1220, column padding 20. Header h56 pt16: "Настройки" Manrope 800 24 | "Применяются сразу" 12 #8FA1BC. Cards margin-top 8 then 12 apart, all r20, #121A2B, 1px #24324F.
1. Theme card padding 12/16: "Тема" Manrope 700 15; tiles row gap 8 mt10; tile flex1, border 2 (#3AA6FF selected, #24324F else) r14, transparent; swatch margin 4 h34 r9 (#14305A Стекло, #2B1B4A GTA, #000 + 1px #2A3856 AMOLED, #EEF2F9 Светлая); label 12/600 #E8EEF8 centred, padding-bottom 6.
2. Card 4/16: rows min52 gap12 border-bottom #1E2A44. "Порт" 14/600 | mono 14 #9AD2FF value. "Secret" | mono "•••• •••• a3f9" | eye button 40x40 r12 #162036 icon 18 (ic_eye, stroke 2). "Fake-TLS домен" + sub 12 dim "Маскировка под обычный сайт" | mono "ya.ru".
3. Card 4/16, rows min56: "Запасные пути Cloudflare"/"Если прямой путь закрыт", "HTTP/2 для медиа"/"Быстрее фото и видео", "Фрагментация TLS"/"Против фильтрации по ClientHello", toggles 48x28.
4. Card 2/16, rows min56: "Расширенные"/"Worker, пул, DC IP, режим Cloudflare" + chevron 18; "Система"/"Батарея, автозапуск, резервная копия" + chevron.
Behaviour (not in concept): rows 1-2-3 open an edit dialog (port, secret incl. "new secret", fake-TLS); toggles call saveQuiet (apply at once); the old Save button is gone.
