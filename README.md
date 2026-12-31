# Swypent

Портретная Android-змейка от автора Swypetris. Игра работает офлайн. Идентификатор приложения: **ru.itoltec.swypent**.

## Как играть

Змейка идёт сама. Свайп в одну из четырёх сторон задаёт поворот на ближайшем шаге. Два допустимых быстрых поворота выполняются по очереди. Короткий тап сразу делает один шаг. Сам шаг очков не даёт. Если после допустимого свайпа палец остаётся на экране 300 мс, темп ускоряется до отпускания. Системная кнопка «Назад» возвращает в меню с кнопкой «Продолжить».

Фрукт занимает одну свободную клетку. Поедание увеличивает длину на один сегмент и начисляет очки по формуле 400 × уровень до поедания. Столкновение со стеной или телом, а также заполнение поля заканчивают партию. В клетку освобождаемого хвоста можно войти на том же шаге.

Marathon предлагает стартовый уровень 1–15. При старте с уровня 1 следующие уровни открываются после 5, 12, 20, 30, 42, 55 и 70 фруктов. Первый переход сокращает интервал шага с 480 до 430 мс; минимальный обычный интервал — 235 мс. Удержание использует 72% обычного интервала с минимумом 175 мс. Продолжение свайпа в ту же сторону сокращает интервал примерно втрое относительно удержания.

Каждые 10 000 очков пополняют коллекцию фруктов партии. Партия продолжается на том же поле до столкновения или заполнения всех 240 клеток.

В настройках доступны 12 тем, случайная тема для новой партии, собственный фон, выбор игровой музыки, звуки, вибрация и её интенсивность. Партия и статистика хранятся локально. Ссылкой на игру можно поделиться через Android.

В разделе «Звук и вибрация» можно включить «Реплики змейки». Змейка комментирует угощения и опасные повороты, иногда подшучивает над игроком, радуется новому рекорду и огорчается после проигрыша. Изначально реплики выключены. Нужен установленный голос Android для работы без сети. Для русского языка игра выбирает один из проверенных женских голосов. Если подходящего голоса нет, змейка молчит. Микрофон не нужен.

## Build and verification

Use JDK 21, the Android SDK 36.1 and this repository's Gradle wrapper.

```powershell
.\gradlew.bat :app:assembleDebug
```

See the [architecture map](ARCHITECTURE.md), [TESTING.md](TESTING.md) and [local PR and release gates](publishing/CI.md). Resource attribution is available in-game and in [legal-notices.json](app/src/main/assets/legal-notices.json). [Privacy policy](app/src/main/assets/privacy.txt)

## Donor reference

Swypetris main at `bb2403f18e46d56e27321522e74c7fc8333eb8ed` was the source for common presentation and tools. At that revision, new games use Marathon with levels 1–15. Easy, Medium and Hard appear in historical results. The older contributor instructions still described those difficulties.

| Swypetris feature | Swypent behavior | Verification |
| --- | --- | --- |
| Intro, menu, settings, contacts, rights | Original layouts, theme skins and navigation with the Swypent artwork | Launch, menu and screen pairs |
| Materials, custom photos and twelve palettes | Adapted cell renderer, original palette and photo storage | Dark/light and font-scale checks, appearance tests |
| Gravity, soft drop and gestures | Automatic steps, one manual step, absolute turns and delayed held acceleration | Controlled-clock tests and Pixel 7 gestures |
| Results and records | Continuous runs, original collection and strict personal-best comparison after a loss | Threshold, restoration and Android tests |
| Menu theme, effects and gameplay playlist | Original Swypent menu loop, donor effects and fanfare, seven shuffled tracks | Playlist tests and packaged asset inspection |
| Offline settings, sharing and update channels | Own namespace, project links and release assets | Same-device package inspection and release metadata tests |
