"""Exercise the gate against real reports and deliberately broken in-memory copies."""
from contextlib import redirect_stdout
from io import StringIO
from copy import deepcopy
import json
from pathlib import Path
import sys
from tempfile import TemporaryDirectory
import unittest
from check_scan import main

base, scan = [json.loads(Path(p).read_text(encoding="utf-8-sig")) for p in sys.argv[1:]]


class ScanGateTests(unittest.TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.bom, self.raw, self.out = (Path(temp.name)/p for p in ("bom", "scan", "summary"))
        self.bom.write_text(json.dumps(base))
        self.raw.write_text(json.dumps(scan))
        self.args = [self.bom, self.raw, self.out]

    def test_inventory_rejections(self):
        self.bom.unlink()
        with self.assertRaises(FileNotFoundError):
            main(self.args)
        for bad in ("{", "{}", json.dumps(dict(base, components=[])),
                    json.dumps(dict(base, dependencies=[]))):
            self.bom.write_text(bad)
            with self.assertRaises((ValueError, KeyError)):
                main(self.args)

    def test_empty_and_incomplete_scan(self):
        for packages in ([], scan["Results"][0]["Packages"][1:]):
            invalid = deepcopy(scan)
            invalid["Results"][0]["Packages"] = packages
            self.raw.write_text(json.dumps(invalid))
            with self.assertRaises(ValueError):
                main(self.args)

    def test_policy_blocks_high_and_critical_after_saving_report(self):
        for severity in ("HIGH", "CRITICAL"):
            blocked = deepcopy(scan)
            blocked["Results"][0]["Vulnerabilities"] = [{"Severity": severity}]
            self.raw.write_text(json.dumps(blocked))
            with self.assertRaises(ValueError):
                main(self.args)
            self.assertEqual(json.loads(self.out.read_text())["counts"][severity], 1)


if __name__ == "__main__":
    with redirect_stdout(StringIO()):
        unittest.main(argv=[sys.argv[0]])
