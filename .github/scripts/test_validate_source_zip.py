"""Unit tests for validate_source_zip.py; uses only the Python standard library."""

import importlib.util
import pathlib
import tempfile
import unittest
import zipfile

MODULE_PATH = pathlib.Path(__file__).with_name("validate_source_zip.py")
SPEC = importlib.util.spec_from_file_location("validate_source_zip", MODULE_PATH)
validator = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(validator)


class SourceZipValidationTests(unittest.TestCase):
    def make_zip(self, root, entries):
        archive = root / "source.zip"
        with zipfile.ZipFile(archive, "w") as output:
            for name, data in entries:
                output.writestr(name, data)
        return archive

    def test_valid_nested_source_extracts(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = self.make_zip(root, [("app/src/Main.kt", "package app"), ("README.md", "Jarvis")])
            destination = root / "out"
            count = validator.validate_and_extract(archive, destination)
            self.assertEqual(count, 2)
            self.assertEqual((destination / "app/src/Main.kt").read_text(), "package app")

    def test_parent_traversal_is_rejected(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = self.make_zip(root, [("../outside.txt", "bad")])
            with self.assertRaisesRegex(ValueError, "Unsafe"):
                validator.validate_and_extract(archive, root / "out")

    def test_absolute_path_is_rejected(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = self.make_zip(root, [("/tmp/outside.txt", "bad")])
            with self.assertRaisesRegex(ValueError, "Absolute"):
                validator.validate_and_extract(archive, root / "out")

    def test_backslash_path_is_rejected(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = self.make_zip(root, [(r"app\..\outside.txt", "bad")])
            with self.assertRaisesRegex(ValueError, "Unsafe"):
                validator.validate_and_extract(archive, root / "out")

    def test_drive_qualified_path_is_rejected(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = self.make_zip(root, [("C:outside.txt", "bad")])
            with self.assertRaisesRegex(ValueError, "Drive-qualified"):
                validator.validate_and_extract(archive, root / "out")

    def test_case_insensitive_duplicate_is_rejected(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = self.make_zip(root, [("App/Main.kt", "one"), ("app/main.kt", "two")])
            with self.assertRaisesRegex(ValueError, "Duplicate"):
                validator.validate_and_extract(archive, root / "out")

    def test_file_cannot_be_parent_of_child(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = self.make_zip(root, [("app", "file"), ("app/src/Main.kt", "child")])
            with self.assertRaisesRegex(ValueError, "parent directory"):
                validator.validate_and_extract(archive, root / "out")

    def test_file_cannot_replace_existing_directory_tree(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = self.make_zip(root, [("app/src/Main.kt", "child"), ("app", "file")])
            with self.assertRaisesRegex(ValueError, "conflicts"):
                validator.validate_and_extract(archive, root / "out")

    def test_duplicate_archive_member_is_rejected(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = self.make_zip(root, [("README.md", "one"), ("README.md", "two")])
            with self.assertRaisesRegex(ValueError, "Duplicate"):
                validator.validate_and_extract(archive, root / "out")

    def test_no_extraction_occurs_when_metadata_validation_fails(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = self.make_zip(root, [("safe.txt", "safe"), ("../bad.txt", "bad")])
            destination = root / "out"
            with self.assertRaises(ValueError):
                validator.validate_and_extract(archive, destination)
            self.assertEqual(list(destination.iterdir()), [])


if __name__ == "__main__":
    unittest.main()
