"""Adversarial changes to the data contract do not require the APK or a television."""
import hashlib
import unittest

import arrays


class Projection(unittest.TestCase):
    def setUp(self):
        self.d = arrays.parse(arrays.CONFIG.read_bytes())

    def test_catalog_digest(self):
        data = arrays.CONFIG.read_text(encoding="utf8").encode()
        contract = arrays.parse((arrays.HERE/"control.json").read_bytes())
        self.assertEqual(hashlib.sha256(data).hexdigest(), contract["configSha256"])
        self.assertEqual(arrays.java_text(arrays.validate(self.d)), arrays.JAVA.read_text(encoding="utf8"))

    def test_invalid_json(self):
        for bad in ('{"a":1,"a":2}', '[NaN]', '[1e999]', '[Infinity]'):
            with self.assertRaises(ValueError):
                arrays.parse(bad)

    def test_missing_and_shifted_controls(self):
        for key in ("settings","player","profiles","policies","bindings","actions","criteria","more"):
            with self.subTest(key=key):
                removed = self.d[key].pop()
                with self.assertRaises(ValueError):
                    arrays.validate(self.d)
                self.d[key].append(removed)
        self.d["player"].reverse()
        with self.assertRaises(ValueError):
            arrays.validate(self.d)

    def test_profile_cannot_set_live_fps(self):
        for key,value in (("measured",True),("targetMs",999),("settingFps",50),("phaseMilli",510)):
            with self.subTest(key=key):
                row = self.d["profiles"][12]
                previous = row[key]
                row[key] = value
                with self.assertRaises(ValueError):
                    arrays.validate(self.d)
                row[key] = previous

    def test_bound_toggle_and_shared_buffer_key(self):
        self.d["player"][27]["default"] = "false"
        with self.assertRaises(ValueError):
            arrays.validate(self.d)
        self.d["player"][27]["default"] = "true"
        self.d["player"][44]["values"].append("999")
        with self.assertRaises(ValueError):
            arrays.validate(self.d)


if __name__ == "__main__":
    unittest.main()
