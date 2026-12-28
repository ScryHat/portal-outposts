"""Exercise the publisher against throwaway catalogs, after `./gradlew build releaseJars`.

MINECRAFT picks the version, as for catalog.py.
"""

import json
from pathlib import Path
import tempfile
import unittest

import catalog

ROOT_README = "| Mod | What it does | Minecraft | Loaders | Latest |\n|---|---|---|---|---|\n"

# Shaped like scryhat-mc-mods as it stands: an older release, in the hand-written format.
OLD_MOD_README = """# Portal Outposts (`portaloutposts`)

## Downloads

| Minecraft | Mod version | Fabric | NeoForge | Changes |
|---|---|---|---|---|
| 1.0 | 0.0 (latest) | [jar](1.0/portaloutposts_1.0_fabric_0.0.jar) | none | [1.0/](1.0/README.md) |

## What it does
An old description.

## Notes
Hand-written text that must survive.
"""


class CatalogTest(unittest.TestCase):
    def setUp(self):
        self.props, self.jars = catalog.validate()
        self.mc, self.version = self.props["minecraft_version"], self.props["mod_version"]
        self.directory = tempfile.TemporaryDirectory()
        self.root = Path(self.directory.name)
        (self.root / "mods").mkdir()
        (self.root / "README.md").write_text(ROOT_README)
        self.mod = self.root / "mods" / catalog.MOD_ID

    def tearDown(self):
        self.directory.cleanup()

    def snapshot(self):
        return {p: p.read_bytes() for p in self.root.rglob("*") if p.is_file()}

    def test_existing_catalog(self):
        (self.mod / "1.0").mkdir(parents=True)
        (self.mod / "1.0" / "portaloutposts_1.0_fabric_0.0.jar").write_bytes(b"old")
        (self.mod / "README.md").write_text(OLD_MOD_README)
        (self.mod / "mod.json").write_text(json.dumps({"name": "Portal Outposts", "requirements": {"1.0": {}}}))
        self.assertFalse(catalog.published(self.root, self.props, self.jars))

        catalog.publish(self.root, self.props, self.jars)
        self.assertTrue(catalog.published(self.root, self.props, self.jars))
        overview = (self.mod / "README.md").read_text()
        self.assertIn("\n\n## Notes\nHand-written text that must survive.\n", overview)
        self.assertNotIn("An old description.", overview)
        self.assertEqual(overview.count("## What it does\n"), 1)
        self.assertIn(f"| {self.mc} | {self.version} (latest) |", overview)
        self.assertIn("| 1.0 | 0.0 |", overview)
        self.assertLess(overview.index(f"| {self.mc} |"), overview.index("| 1.0 |"))
        self.assertEqual(overview.count("(latest)"), 1)
        root = (self.root / "README.md").read_text()
        self.assertIn(f"| {self.mc}, 1.0 | Fabric, NeoForge | {self.version} |", root)
        site = json.loads((self.mod / "mod.json").read_text())
        self.assertEqual(list(site["requirements"]), [self.mc, "1.0"])
        self.assertEqual(set(site["requirements"][self.mc]), {"fabric", "neoforge"})
        newest = self.props["newest_minecraft_version"]
        self.assertEqual(site.get("worksOn", {}).get(self.mc, []), [newest] if newest != self.mc else [])
        details = (self.mod / self.mc / "README.md").read_text()
        self.assertIn(f"Works on Minecraft {catalog.supported(self.props)}.", details)
        self.assertIn(f"### {self.version} (", details)
        self.assertIn(f"| NeoForge | {self.props['neoforge_version']} or newer", details)
        for jar in self.jars:
            self.assertEqual((self.mod / self.mc / jar.name).read_bytes(), jar.read_bytes())
            self.assertIn(f"[jar]({self.mc}/{jar.name})", overview)
            self.assertIn(f"[{jar.name}]({jar.name})", details)

    def test_new_catalog_repeat_and_refuse(self):
        catalog.publish(self.root, self.props, self.jars)
        overview = (self.mod / "README.md").read_text()
        self.assertIn(f"| {self.mc} | {self.version} (latest) |", overview)
        self.assertEqual(overview.count("## What it does\n"), 1)
        self.assertNotIn("## What it changes", overview)

        before = self.snapshot()
        catalog.publish(self.root, self.props, self.jars)
        self.assertEqual(self.snapshot(), before, "publishing the same build twice must change nothing")

        (self.mod / self.mc / self.jars[-1].name).write_bytes(b"a different build")
        before = self.snapshot()
        self.assertTrue(catalog.published(self.root, self.props, self.jars))
        with self.assertRaisesRegex(SystemExit, "Bump mod_version"):
            catalog.publish(self.root, self.props, self.jars)
        self.assertEqual(self.snapshot(), before)


if __name__ == "__main__":
    unittest.main()
