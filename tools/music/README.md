# Нотные источники и собственные записи

Игровые треки записаны собственным синтезатором в Ogg Vorbis. Для меню создана отдельная мелодия Swypent.
Готовые записи входят в APK. Нотные данные для синтеза хранятся в `tools/music/scores/`.

| Трек | Источник нот | Использование |
|---|---|---|
| Калинка | Иван Ларионов; https://www.freesheetmusic.net/music/worldfolk/russian/kalinka.pdf | Полная мелодия куплета и припева, нотный MIDI без автоаккомпанемента |
| Камаринская | Народная; https://www.freesheetmusic.net/music/worldfolk/russian/kamarynska.pdf | Вся записанная плясовая тема с повторами и вариантами, не фантазия Глинки |
| Барыня | Народная; https://www.freesheetmusic.net/music/worldfolk/russian/barinya.pdf | Оба колена народной темы с повторами |
| Светит месяц | Народная; https://balalaika.org.ru/svetit-mesyac.htm | Только народная тема: раздел 1, 16 тактов. Современные вариации из остальных разделов не заимствованы |
| Во саду ли, в огороде | Народная; https://www.freesheetmusic.net/music/worldfolk/russian/vo%20sadu%20ly%20v%20ohorode.pdf | Полная строфа, 8 тактов |
| Трепак | П. И. Чайковский; нотная редакция George Luft, https://scorebase.org/scores/194750 (PDMX) | Полный номер: 69 записанных тактов, 84 с повтором и двумя вольтами; транспонирован обратно в G, собственные тембры и перкуссия |
| Танец Феи Драже | П. И. Чайковский; https://scorebase.org/scores/1441 (PDMX), источник MusicXML: Partition originale | Полные 84 такта и 22 партии; собственный электронный синтез и перкуссия |

Партитура для сверки пьес Чайковского: https://imslp.org/wiki/The_Nutcracker_(suite),_Op.71a_(Tchaikovsky,_Pyotr)
PDMX: Phillip Long, Zachary Novack, Taylor Berg-Kirkpatrick, Julian McAuley,
«PDMX: A Large-Scale Public Domain MusicXML Dataset for Symbolic Music Processing», ICASSP 2025.
https://github.com/pnlong/PDMX — опубликованный корпус public-domain нот.
В использованных XML нет внутренних меток copyright/rights, противоречащих маркировке каталога.
Названия авторов нотных редакций сохранены; автоаккомпанемент ABC не копируется.

## Генерация одной командой

`pwsh -File tools/Generate-Music.ps1 -Python <python.exe>`

Нужны Python 3.11+ с numpy 2.3.5 и PowerShell 7.
`tools/music/Setup-Music.ps1 -Python <python.exe>` устанавливает локальные зависимости и закреплённый кодировщик.
Генератор звука читает готовые события из `tools/music/scores/*.json`. Сборка APK использует записи из ресурсов приложения.

FFmpeg 8.1.2 essentials build:
https://www.gyan.dev/ffmpeg/builds/packages/ffmpeg-8.1.2-essentials_build.zip
SHA256: DB580001CAA24AC104C8CB856CD113A87B0A443F7BDF47D8C12B1D740584A2EC
Кодировщик — libvorbis, качество 4, постоянный serial 42, без временных метаданных.
FFmpeg используется только как инструмент сборки и не включается в APK.
Его лицензия и сведения об исходниках входят в архив дистрибутива: https://ffmpeg.org/legal.html

Народные мелодии звучат целиком в каждом проведении: вступление, вариации с передачей мелодии между инструментами,
инструментальная середина, каденция. Для каждой темы собственная гармонизация, бас и арпеджио.
Темп постоянный, не зависит от скорости игры. Фея Драже — 90 BPM, Трепак — 144 BPM.
Готовые записи имеют естественную длину: Трепак не растянут до трёх минут.

`app/build/reports/audio` содержит исходные WAV, 30-секундные образцы,
`playlist-report.json` (форма, длительности, хеши) и `decoded-validation.json` (пики после Vorbis).
Проверка: `pwsh -File tools/Check-Music.ps1 -Python <python.exe>`.


## Повторное извлечение нот

Чтобы заново получить JSON с нотами, скачайте четыре MIDI из каталога FreeSheetMusic по ссылкам в таблице и сохраните их под указанными именами в `tools/music/sources/`. PDF нужны только для сверки нот. Сравните SHA-256 командой `Get-FileHash` и запускайте извлечение при совпадении всех четырёх MIDI. При расхождении хешей существующие JSON остаются доступны для синтеза.

Установите зависимости через `tools/music/Setup-Music.ps1`, затем запустите `python tools/music/build_scores.py` из корня проекта. Скрипт использует mido 1.3.3, извлекает мелодию с канала 0 и пересоздаёт семь файлов в `tools/music/scores/`. Проверьте результат командой `git diff -- tools/music/scores`.

| Локальный файл | Ссылка на источник | SHA-256 исходных байтов |
|---|---|---|
| `kalinka.mid` | [MID](https://www.freesheetmusic.net/music/worldfolk/russian/kalinka.mid) | `527d70dc40bad5f97cb69a3ccf909705cec2289b64bc22953dc004f9d264f554` |
| `kalinka.pdf` | [PDF](https://www.freesheetmusic.net/music/worldfolk/russian/kalinka.pdf) | `385462c2159e58b7f6f93e539abafd3a2b3536bcc05eb2225870d56106c268ee` |
| `kamarinskaya.mid` | [MID](https://www.freesheetmusic.net/music/worldfolk/russian/kamarynska.mid) | `304236c1bc1412c5337e5e9ee3e8da0eb70b57da101d2ef98d8ffb09a0256e92` |
| `kamarinskaya.pdf` | [PDF](https://www.freesheetmusic.net/music/worldfolk/russian/kamarynska.pdf) | `d7cdeea96e3c0c5085be5dc823c5ccc30b0cbfb93bfd2bbf53cb0bc0fc722314` |
| `barynya.mid` | [MID](https://www.freesheetmusic.net/music/worldfolk/russian/barinya.mid) | `1f64ba74d649eacf3fa65daa4fb2a8fe9c1cae3c06fcb6a517985a1d02dde6bf` |
| `barynya.pdf` | [PDF](https://www.freesheetmusic.net/music/worldfolk/russian/barinya.pdf) | `9fa09b98f7d2344eb65a78f026e8752eeafb66623ccec5faee92f0ec48ffddc8` |
| `vo_sadu.mid` | [MID](https://www.freesheetmusic.net/music/worldfolk/russian/vo%20sadu%20ly%20v%20ohorode.mid) | `c07bd9ad985af46ed27343a1a4eb9a77a86d4d7d4ee713dceeb60998acaa92b8` |
| `vo_sadu.pdf` | [PDF](https://www.freesheetmusic.net/music/worldfolk/russian/vo%20sadu%20ly%20v%20ohorode.pdf) | `67555164e466cdccd1c8c4dd5df0cbed9e57989ba54078856e85fa7f3f065066` |
| `svetit-mesyac-tabs.pdf` | [Табулатура «Светит месяц», раздел «Скачать табы»](https://balalaika.org.ru/svetit-mesyac.htm) | `d0a1eda5ccdd9ad7efc2aeefb37acf7cb5a72ad62fce0f7b62744ec826b93700` |

Для «Светит месяц» в скрипте записаны 16 тактов народной темы. Табулатура служит справочным источником.

## Насыщенная Sega-аранжировка


Для пяти игровых тем в `PROFILES` записаны собственные гармонические карты, ведущие тембры, аккордовые инструменты и характер ритма. Для «Во саду ли, в огороде» сопровождение и заключение согласованы с ми-минорным окончанием мелодии. Автоматический выбор одного аккорда по частоте нот удалён. Основная мелодия остаётся полной; через каждые восемь четвертей меняется ведущий инструмент, между фразами звучат ответы электропиано. Бас использует синкопы, квинты, октавы и переходы к следующему корню. Аккорды короткие, без непрерывной подложки. Полные партитуры Чайковского сохранены; группам назначены разные тембры, динамика и изменяемый ритм.

Собственный синтез: FM-духовые, язычковый лид, электропиано, стеклянный щипок, FM-гитара, орган, короткие струнные, бас, арпеджио и колокольчики. Ударные: бочка, малый, хлопок, закрытый/открытый хэт, высокий/низкий том и тарелка. Сбивки через четыре двухдольных такта; разреженная инструментальная середина отделяет повторения.

Баланс: RMS не выше 0.13, линейное ограничение усиления по пику 0.76, без жёсткого клиппинга. Проверка после Vorbis требует разброс RMS между песнями менее 3 дБ, отсутствия отмены каналов в моно, плавного конца и не менее 12 использованных тембров/видов перкуссии. Состав инструментов, гармонии и разделы записаны в `playlist-report.json`. Эти измерения проверяют техническое качество; художественное впечатление оценивается при прослушивании.

Приложение позволяет слушать одну песню или случайную очередь без повторов в игре и настройках. Между песнями и повторами 1,5 секунды. Режим «Выключена» отключает и фанфары.
