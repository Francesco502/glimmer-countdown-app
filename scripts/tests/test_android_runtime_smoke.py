import importlib.util
from pathlib import Path
import unittest

spec = importlib.util.spec_from_file_location(
    "android_runtime_smoke", Path(__file__).resolve().parents[1] / "android-runtime-smoke.py"
)
smoke_module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(smoke_module)


class InputMethodRecoveryTest(unittest.TestCase):
    def probe(self, responses):
        smoke = object.__new__(smoke_module.Smoke)
        calls = []
        remaining = iter(responses)

        def text(*args):
            calls.append(args)
            response = next(remaining)
            if isinstance(response, Exception):
                raise response
            return response

        smoke.text = text
        smoke.run = lambda *args, **kwargs: calls.append((args, kwargs))
        return smoke, calls

    def test_reconnect_repeats_only_the_read_only_probe(self):
        smoke, calls = self.probe([
            smoke_module.SmokeFailure("offline"),
            smoke_module.SmokeFailure("transport interrupted"),
            "mInputShown=false",
        ])
        self.assertEqual("mInputShown=false", smoke.input_method_state())
        self.assertEqual([
            ("shell", "dumpsys", "input_method"),
            (("wait-for-device",), {"timeout": 15}),
            ("shell", "dumpsys", "input_method"),
            (("wait-for-device",), {"timeout": 15}),
            ("shell", "dumpsys", "input_method"),
        ], calls)

    def test_persistent_failure_still_fails_after_three_reads(self):
        smoke, calls = self.probe([smoke_module.SmokeFailure("offline")] * 3)
        with self.assertRaisesRegex(smoke_module.SmokeFailure, "offline"):
            smoke.input_method_state()
        self.assertEqual(5, len(calls))


class ShareMediaCompatibilityTest(unittest.TestCase):
    def test_modern_android_requires_published_media_and_expected_location(self):
        row = {"mime_type": "image/png", "relative_path": "Pictures/TimeAPK/", "is_pending": "1"}
        self.assertFalse(smoke_module.share_media_published(row))
        row["is_pending"] = "0"
        self.assertTrue(smoke_module.share_media_published(row))
        row["relative_path"] = "Pictures/Other"
        with self.assertRaises(smoke_module.SmokeFailure):
            smoke_module.share_media_published(row)


class UpgradeVersionTest(unittest.TestCase):
    def test_upgrade_compares_the_solar_date_in_a_dual_calendar_row(self):
        smoke = object.__new__(smoke_module.Smoke)
        for date in ("2026.11.25", "2026-11-25"):
            with self.subTest(date=date):
                row = smoke_module.ET.fromstring(f'''<node clickable="true">
                    <node text="Date"/>
                    <node text="{date}"/>
                    <node text="Ganzhi Bingwu · Lunar month 10, day 17"/>
                </node>''')
                smoke.seek = lambda *args, **kwargs: row
                self.assertEqual(date, smoke.date_text())

    def test_date_text_keeps_scrolling_past_top_clipped_date_row(self):
        smoke = object.__new__(smoke_module.Smoke)
        smoke.last_xml = None
        clipped = smoke_module.UiTree('''<hierarchy><node package="com.example.timeapk" class="android.widget.ScrollView" scrollable="true" bounds="[0,231][1080,1597]"><node package="com.example.timeapk" clickable="true" enabled="true" bounds="[84,168][999,289]"><node package="com.example.timeapk" text="日期" bounds="[84,231][389,249]"/><node package="com.example.timeapk" text="岁次 丙午 十月 廿四" bounds="[700,231][999,277]"/></node></node></hierarchy>''')
        full = smoke_module.UiTree('''<hierarchy><node package="com.example.timeapk" class="android.widget.ScrollView" scrollable="true" bounds="[0,231][1080,1597]"><node package="com.example.timeapk" clickable="true" enabled="true" bounds="[84,681][999,783]"><node package="com.example.timeapk" text="日期" bounds="[84,710][389,755]"/><node package="com.example.timeapk" text="2026.12.02" bounds="[818,681][999,734]"/><node package="com.example.timeapk" text="岁次 丙午 十月 廿四" bounds="[700,734][999,783]"/></node></node></hierarchy>''')
        trees = iter([clipped, full])
        swipes = []
        smoke.tree = lambda: next(trees)
        smoke.run = lambda *args, **kwargs: swipes.append(args)
        self.assertEqual("2026.12.02", smoke.date_text())
        self.assertEqual(1, len(swipes))
        self.assertIn("swipe", swipes[0])

    def test_upgrade_requires_434_baseline_and_435_candidate(self):
        self.assertEqual(("4.3.4", "34"), smoke_module.UPGRADE_BASELINE)
        self.assertEqual(("4.3.5", "35"), smoke_module.UPGRADE_CANDIDATE)
        for expected in (smoke_module.UPGRADE_BASELINE, smoke_module.UPGRADE_CANDIDATE):
            smoke_module.require_version(dict(versionName=expected[0], versionCode=expected[1]), expected)
        for name, code in (("4.3.0", "30"), ("4.3.4", "34"), ("4.3.5", "34"), ("4.3.4", "35")):
            with self.subTest(name=name, code=code), self.assertRaises(smoke_module.SmokeFailure):
                smoke_module.require_version(dict(versionName=name, versionCode=code), smoke_module.UPGRADE_CANDIDATE)

    def test_capture_uses_source_version_only_for_debug_builds(self):
        self.assertEqual(smoke_module.source_version(), smoke_module.capture_version("  pkgFlags=[ DEBUGGABLE HAS_CODE ]", None))
        self.assertEqual(smoke_module.UPGRADE_CANDIDATE, smoke_module.capture_version("  flags=[ HAS_CODE ]", None))

    def test_workflow_pins_the_published_434_baseline(self):
        root = Path(__file__).resolve().parents[2]
        workflow = (root / ".github/workflows/android-apk-qa.yml").read_text(encoding="utf-8")
        evidence = (root / "docs/releases/v4.3.4-development.md").read_text(encoding="utf-8")
        baseline_sha256 = "45d91e80b5bdf0d0455bcefd468771c38a2453b15d752cc6bc252e3bfbb58ac9"
        baseline_size = 7_598_171
        self.assertIn("verify_apk baseline 4.3.4 34", workflow)
        self.assertIn("verify_apk candidate 4.3.5 35", workflow)
        self.assertIn("releases/download/v4.3.4/glimmer-countdown-4-3-4.apk", workflow)
        self.assertIn(baseline_sha256, workflow)
        self.assertIn(str(baseline_size), workflow)
        self.assertIn(baseline_sha256, evidence)
        self.assertIn(f"{baseline_size:,} bytes", evidence)


if __name__ == "__main__":
    unittest.main()
