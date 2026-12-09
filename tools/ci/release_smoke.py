"""Exercise the actual signed release through accessibility, without a test APK."""

import argparse
from contextlib import contextmanager
import json
from pathlib import Path
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET


def node_has_label(node, *labels):
    return node.get('enabled') == 'true' and any(
        node.get(attribute, '').casefold() == label.casefold()
        for attribute in ('text', 'content-desc') for label in labels)


def game_over_score(nodes):
    """Find the result card's numeric score immediately before its unit."""
    labels = [node.get('text') or node.get('content-desc') for node in nodes
              if node.get('enabled') == 'true']
    labels = [label for label in labels if label]
    if not {'Игра окончена', 'Итоги партии'}.issubset(labels):
        return None
    return next((''.join(score.split()) for score, unit in zip(labels, labels[1:])
                 if unit == 'очков' and re.fullmatch(r'[0-9]+|[0-9]{1,3}(?:[ \u00a0\u202f][0-9]{3})+', score)),
                None)


@contextmanager
def smoke_diagnostics(adb, output, observations):
    """Attempt every diagnostic without replacing a failure from the exercised UI."""
    failed = False
    try:
        yield
    except BaseException:
        failed = True
        raise
    finally:
        errors = []
        log = ''
        try:
            (output / 'observations.json').write_text(
                json.dumps(observations, ensure_ascii=False, indent=2), encoding='utf-8')
        except OSError as error:
            errors.append(error)
        try:
            log = adb('logcat', '-d', '-v', 'threadtime')
            (output / 'logcat.txt').write_text(log, encoding='utf-8')
        except (OSError, subprocess.SubprocessError) as error:
            errors.append(error)
        try:
            adb('shell', 'rm', '/sdcard/swypent-release-smoke.xml')
        except (OSError, subprocess.SubprocessError) as error:
            errors.append(error)
        for error in errors:
            print(f'Release smoke diagnostics failed: {error}', file=sys.stderr)
        if not failed:
            if errors:
                raise RuntimeError('Release smoke diagnostics are incomplete') from errors[0]
            if 'FATAL EXCEPTION' in log and 'Process: ru.itoltec.swypent' in log:
                raise RuntimeError('Signed release produced an Android runtime crash')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--serial', required=True)
    parser.add_argument('--apk', type=Path, required=True)
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    observations = []

    def adb(*command, binary=False):
        completed = subprocess.run(['adb', '-s', args.serial, *command],
                                   capture_output=True, timeout=40, check=True)
        return completed.stdout if binary else completed.stdout.decode('utf-8', errors='replace')

    def nodes():
        adb('shell', 'uiautomator', 'dump', '--compressed', '/sdcard/swypent-release-smoke.xml')
        xml = adb('shell', 'cat', '/sdcard/swypent-release-smoke.xml')
        return list(ET.fromstring(xml).iter('node'))

    def wait_for(probe, description):
        deadline = time.monotonic() + 60
        while time.monotonic() < deadline:
            result = probe(nodes())
            if result is not None:
                return result
            time.sleep(.5)
        raise RuntimeError(f'Release UI did not expose {description}')

    def find(*labels):
        def find_label(snapshot):
            return next((node for node in snapshot if node_has_label(node, *labels)), None)
        return wait_for(find_label, f'any of {labels!r}')

    def click(label, pause_during_play=False):
        node = find(label)
        bounds = re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', node.get('bounds', ''))
        if not bounds:
            raise RuntimeError('Release UI node has invalid bounds')
        left, top, right, bottom = map(int, bounds.groups())
        x, y = (left + right) // 2, (top + bottom) // 2
        if pause_during_play:
            # Issue Back on the device while Snake is alive. Waiting for an
            # accessibility dump here can let the snake hit the first wall.
            adb('shell', f'input tap {x} {y} && sleep 0.45 && input keyevent KEYCODE_BACK')
        else:
            adb('shell', 'input', 'tap', str(x), str(y))
        observations.append(f'clicked {label}')

    def screenshot(name):
        (args.output / f'{name}.png').write_bytes(adb('exec-out', 'screencap', '-p', binary=True))

    adb('logcat', '-c')
    installation = adb('install', '-r', str(args.apk))
    if 'Success' not in installation:
        raise RuntimeError('Signed release APK installation did not succeed')
    with smoke_diagnostics(adb, args.output, observations):
        adb('shell', 'am', 'start', '-W', '-n', 'ru.itoltec.swypent/.MainActivity')
        find('Новая игра')
        screenshot('release-menu')
        click('Настройки')
        find('ИГРОВОЙ ПРОЦЕСС')
        screenshot('release-settings')
        adb('shell', 'input', 'keyevent', 'KEYCODE_BACK')
        find('Новая игра')
        click('Новая игра', pause_during_play=True)
        click('Продолжить', pause_during_play=True)
        click('Продолжить')
        screenshot('release-game')
        # A randomly placed fruit on the straight path can prompt for a record name.
        end_screen = find('Игра окончена', 'Новый рекорд')
        if node_has_label(end_screen, 'Новый рекорд'):
            adb('shell', 'input', 'keyevent', 'KEYCODE_BACK')
            find('Игра окончена')
        score = wait_for(game_over_score, 'the game-over result and numeric score')
        screenshot('release-result')
        observations.append('signed release launch, settings, game, pause/continue and wall collision passed')
        observations.append(f'signed game-over result showed {score} очков')
    print('Actual signed release smoke passed: menu, settings, new game, pause, Continue and game-over score.')


if __name__ == '__main__':
    main()
