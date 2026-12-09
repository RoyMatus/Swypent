"""Keep original release failures and independently attempt all diagnostics."""

from contextlib import redirect_stderr
import io
import json
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import Mock, patch
import xml.etree.ElementTree as ET

from release_smoke import game_over_score, node_has_label, smoke_diagnostics


class ReleaseSmokeResultTests(unittest.TestCase):
    @staticmethod
    def nodes(*labels):
        return [ET.Element('node', {'text': label, 'enabled': 'true'}) for label in labels]

    def test_current_result_exposes_zero_and_nonzero_scores(self):
        for score in ('0', '125'):
            with self.subTest(score=score):
                nodes = self.nodes('Игра окончена', 'Итоги партии', 'Марафон', score, '', 'очков')
                self.assertEqual(score, game_over_score(nodes))

    def test_grouped_game_over_scores_use_the_same_numeric_result(self):
        for displayed in ('8 400', '8\u00a0400', '8\u202f400', '9 223 372 036 854 775 807'):
            with self.subTest(displayed=displayed):
                nodes = self.nodes('Игра окончена', 'Итоги партии', displayed, 'очков')
                self.assertEqual(''.join(displayed.split()), game_over_score(nodes))

    def test_invalid_grouping_is_not_a_score(self):
        self.assertIsNone(game_over_score(self.nodes('Игра окончена', 'Итоги партии', '8 40', 'очков')))

    def test_new_record_heading_matches_either_accessible_capitalization(self):
        for attribute in ('text', 'content-desc'):
            for title in ('Новый рекорд', 'НОВЫЙ РЕКОРД'):
                with self.subTest(attribute=attribute, title=title):
                    node = ET.Element('node', {attribute: title, 'enabled': 'true'})
                    self.assertTrue(node_has_label(node, 'Новый рекорд'))
                    self.assertFalse(node_has_label(node, 'Игра окончена'))

    def test_title_and_score_label_without_score_do_not_pass(self):
        self.assertIsNone(game_over_score(self.nodes('Игра окончена', 'Итоги партии', 'очков', '25')))

    def test_score_on_a_different_screen_does_not_pass(self):
        self.assertIsNone(game_over_score(self.nodes('Результаты', 'История рекордов', '25', 'очков')))


class ReleaseSmokeDiagnosticsTests(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.output = Path(self.directory.name)
        self.adb = Mock(return_value='normal log')
        self.observations = ['clicked settings']
        self.stderr = io.StringIO()

    def test_success_retains_observations_log_and_cleanup(self):
        with smoke_diagnostics(self.adb, self.output, self.observations):
            pass
        self.assertEqual(self.observations, json.loads((self.output / 'observations.json').read_text()))
        self.assertEqual('normal log', (self.output / 'logcat.txt').read_text())
        self.adb.assert_any_call('shell', 'rm', '/sdcard/swypent-release-smoke.xml')

    def test_ui_error_survives_log_and_cleanup_failures(self):
        self.adb.side_effect = subprocess.CalledProcessError(1, 'adb')
        original = RuntimeError('UI did not expose Continue')
        with redirect_stderr(self.stderr), self.assertRaises(RuntimeError) as caught:
            with smoke_diagnostics(self.adb, self.output, self.observations):
                raise original
        self.assertIs(caught.exception, original)
        self.assertEqual(2, self.adb.call_count)
        self.assertTrue((self.output / 'observations.json').exists())
        self.assertIn('diagnostics failed', self.stderr.getvalue())

    def test_passing_ui_with_missing_log_still_fails(self):
        self.adb.side_effect = [subprocess.TimeoutExpired('adb', 40), '']
        with redirect_stderr(self.stderr), self.assertRaisesRegex(RuntimeError, 'diagnostics are incomplete'):
            with smoke_diagnostics(self.adb, self.output, self.observations):
                pass
        self.assertTrue((self.output / 'observations.json').exists())
        self.assertEqual(2, self.adb.call_count)

    def test_observation_write_failure_does_not_prevent_other_diagnostics(self):
        original_write = Path.write_text

        def write(path, *args, **kwargs):
            if path.name == 'observations.json':
                raise OSError('disk unavailable')
            return original_write(path, *args, **kwargs)

        with patch.object(Path, 'write_text', write), redirect_stderr(self.stderr):
            with self.assertRaisesRegex(RuntimeError, 'diagnostics are incomplete'):
                with smoke_diagnostics(self.adb, self.output, self.observations):
                    pass
        self.assertTrue((self.output / 'logcat.txt').exists())
        self.assertEqual(2, self.adb.call_count)

    def test_android_crash_is_still_rejected(self):
        self.adb.return_value = 'FATAL EXCEPTION\nProcess: ru.itoltec.swypent'
        with self.assertRaisesRegex(RuntimeError, 'runtime crash'):
            with smoke_diagnostics(self.adb, self.output, self.observations):
                pass

    def test_cleanup_failure_after_passing_ui_is_not_silenced(self):
        self.adb.side_effect = ['normal log', subprocess.CalledProcessError(1, 'adb')]
        with redirect_stderr(self.stderr), self.assertRaisesRegex(RuntimeError, 'diagnostics are incomplete'):
            with smoke_diagnostics(self.adb, self.output, self.observations):
                pass
        self.assertTrue((self.output / 'logcat.txt').exists())


if __name__ == '__main__':
    unittest.main()
