# Swypent

Портретная Android-змейка от автора Swypetris. Игра работает офлайн. Идентификатор приложения: **ru.itoltec.swypent**.

## Как играть

Змейка идёт сама. Свайп в одну из четырёх сторон задаёт поворот на ближайшем шаге. Два допустимых быстрых поворота выполняются по очереди. Короткий тап сразу делает один шаг и даёт 1 очко, если шаг удался. Если после допустимого свайпа палец остаётся на экране 300 мс, темп ускоряется до отпускания. Системная кнопка «Назад» возвращает в меню с кнопкой «Продолжить».

Фрукт занимает одну свободную клетку. Поедание увеличивает длину на один сегмент и даёт 400 × текущий уровень очков. Столкновение со стеной или телом, а также заполнение поля заканчивают партию. В клетку освобождаемого хвоста можно войти на том же шаге.

Marathon предлагает стартовый уровень 1–15. Уровень равен большему из двух значений: стартового уровня и 1 плюс число съеденных фруктов, делённое на 10 с округлением вниз. Движение начинается с интервала 480 мс на уровне 1 и ускоряется постепенно до 235 мс. Удержание использует 72% обычного интервала с минимумом 175 мс.

Каждые 10 000 очков приносят коллекционный фрукт в HUD. На 80 000 очков завершается первый круг. Нажми «Следующий круг», чтобы начать на свободном поле, сохранив очки, уровень и излишек. На уровне 1 при игре без тапов первый порог пересекается на 18-м фрукте, первый круг — на 59-м. Поле вмещает 240 сегментов.

В настройках доступны 12 тем, случайная тема для нового круга, собственный фон, выбор игровой музыки, звуки, вибрация и её интенсивность. Партия и статистика хранятся локально. Победной открыткой и ссылкой на игру можно поделиться через Android.

## Build and verification

Use JDK 21, the Android SDK 36.1 and this repository's Gradle wrapper.

```powershell
.\gradlew.bat :app:assembleDebug
```

See [TESTING.md](TESTING.md) and [local PR and release gates](publishing/CI.md). Resource attribution is available in-game and in [legal-notices.json](app/src/main/assets/legal-notices.json). [Privacy policy](app/src/main/assets/privacy.txt)

## Donor reference

Swypetris main at `bb2403f18e46d56e27321522e74c7fc8333eb8ed` was the source for common presentation and tools. At that revision, new games use Marathon with levels 1–15. Easy, Medium and Hard appear in historical results. The older contributor instructions still described those difficulties.

| Swypetris feature | Swypent behavior | Verification |
| --- | --- | --- |
| Intro, menu, settings, contacts, rights | Original layouts, theme skins and navigation with the Swypent artwork | Launch, menu and screen pairs |
| Materials, custom photos and twelve palettes | Adapted cell renderer, original palette and photo storage | Dark/light and font-scale checks, appearance tests |
| Gravity, soft drop and gestures | Automatic steps, one manual step, absolute turns and delayed held acceleration | Controlled-clock tests and Pixel 7 gestures |
| Results, records and eight-fruit rounds | Snake score events, original collection, celebration, next round and postcard | Threshold, restoration and Android tests |
| Menu theme, effects and gameplay playlist | Original Swypent menu loop, donor effects and fanfare, seven shuffled tracks | Playlist tests and packaged asset inspection |
| Offline settings, sharing and update channels | Own namespace, project links and release assets | Same-device package inspection and release metadata tests |
