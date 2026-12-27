"""Unit tests for validate_source_zip.py; uses only the Python standard library."""

import importlib.util
import pathlib
import stat
import struct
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


    def test_empty_archive_is_rejected(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = root / "empty.zip"
            with zipfile.ZipFile(archive, "w"):
                pass
            with self.assertRaisesRegex(ValueError, "empty"):
                validator.validate_and_extract(archive, root / "out")

    def test_symbolic_link_entry_is_rejected(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = root / "symlink.zip"
            info = zipfile.ZipInfo("link")
            info.create_system = 3
            info.external_attr = (stat.S_IFLNK | 0o777) << 16
            with zipfile.ZipFile(archive, "w") as output:
                output.writestr(info, "target")
            with self.assertRaisesRegex(ValueError, "special file"):
                validator.validate_and_extract(archive, root / "out")

    def test_existing_nonempty_destination_is_rejected(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = self.make_zip(root, [("safe.txt", "safe")])
            destination = root / "out"
            destination.mkdir()
            (destination / "keep.txt").write_text("keep")
            with self.assertRaisesRegex(ValueError, "new or empty"):
                validator.validate_and_extract(archive, destination)
            self.assertEqual((destination / "keep.txt").read_text(), "keep")

    def test_symlink_destination_is_rejected(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = self.make_zip(root, [("safe.txt", "safe")])
            real_destination = root / "real"
            real_destination.mkdir()
            link_destination = root / "linked"
            link_destination.symlink_to(real_destination, target_is_directory=True)
            with self.assertRaisesRegex(ValueError, "symbolic link"):
                validator.validate_and_extract(archive, link_destination)
            self.assertEqual(list(real_destination.iterdir()), [])

    def test_suspicious_compression_ratio_is_rejected(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = root / "ratio.zip"
            with zipfile.ZipFile(archive, "w", compression=zipfile.ZIP_DEFLATED) as output:
                output.writestr("repetitive.txt", "A" * 4096)
            original_limit = validator.MAX_COMPRESSION_RATIO
            try:
                validator.MAX_COMPRESSION_RATIO = 2
                with self.assertRaisesRegex(ValueError, "compression ratio"):
                    validator.validate_and_extract(archive, root / "out")
            finally:
                validator.MAX_COMPRESSION_RATIO = original_limit

    def test_compressed_archive_size_limit_is_enforced(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = self.make_zip(root, [("safe.txt", "safe")])
            original_limit = validator.MAX_ARCHIVE_SIZE
            try:
                validator.MAX_ARCHIVE_SIZE = archive.stat().st_size - 1
                with self.assertRaisesRegex(ValueError, "archive size limit"):
                    validator.validate_and_extract(archive, root / "out")
            finally:
                validator.MAX_ARCHIVE_SIZE = original_limit

    def test_oversized_archive_is_rejected_before_destination_creation(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = self.make_zip(root, [("safe.txt", "safe")])
            destination = root / "out"
            original_limit = validator.MAX_ARCHIVE_SIZE
            try:
                validator.MAX_ARCHIVE_SIZE = 1
                with self.assertRaisesRegex(ValueError, "compressed archive size limit"):
                    validator.validate_and_extract(archive, destination)
            finally:
                validator.MAX_ARCHIVE_SIZE = original_limit
            self.assertFalse(destination.exists())

    def test_directory_entry_with_file_data_is_rejected(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = self.make_zip(root, [("folder/", "unexpected")])
            with self.assertRaisesRegex(ValueError, "contains file data"):
                validator.validate_and_extract(archive, root / "out")

    def test_single_file_size_limit_is_enforced(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = self.make_zip(root, [("large.txt", "12345")])
            original_limit = validator.MAX_SINGLE_FILE
            try:
                validator.MAX_SINGLE_FILE = 4
                with self.assertRaisesRegex(ValueError, "too large"):
                    validator.validate_and_extract(archive, root / "out")
            finally:
                validator.MAX_SINGLE_FILE = original_limit

    def test_entry_count_limit_is_enforced(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = self.make_zip(root, [("one.txt", "1"), ("two.txt", "2")])
            original_limit = validator.MAX_ENTRIES
            try:
                validator.MAX_ENTRIES = 1
                with self.assertRaisesRegex(ValueError, "too many entries"):
                    validator.validate_and_extract(archive, root / "out")
            finally:
                validator.MAX_ENTRIES = original_limit

    def test_noncanonical_empty_path_segment_is_rejected(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = self.make_zip(root, [("app//Main.kt", "bad")])
            with self.assertRaisesRegex(ValueError, "non-canonical"):
                validator.validate_and_extract(archive, root / "out")


    def test_embedded_nul_in_central_directory_name_is_rejected(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = self.make_zip(root, [("safe.txt", "safe")])
            raw = archive.read_bytes()
            self.assertIn(b"safe.txt", raw)
            # Keep the filename byte length unchanged while corrupting both ZIP
            # filename records. ZipInfo.filename truncates at NUL, but
            # ZipInfo.orig_filename retains it for the validator to reject.
            archive.write_bytes(raw.replace(b"safe.txt", b"safe\x00txt", 2))
            with self.assertRaisesRegex(ValueError, "Unsafe"):
                validator.validate_and_extract(archive, root / "out")


    def test_encrypted_entry_flag_is_rejected(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = self.make_zip(root, [("secret.txt", "payload")])
            raw = bytearray(archive.read_bytes())
            local_signature = b"PK\x03\x04"
            central_signature = b"PK\x01\x02"
            local_offset = raw.index(local_signature)
            central_offset = raw.index(central_signature)
            local_flags = struct.unpack_from("<H", raw, local_offset + 6)[0]
            central_flags = struct.unpack_from("<H", raw, central_offset + 8)[0]
            struct.pack_into("<H", raw, local_offset + 6, local_flags | 0x1)
            struct.pack_into("<H", raw, central_offset + 8, central_flags | 0x1)
            archive.write_bytes(raw)
            with self.assertRaisesRegex(ValueError, "Encrypted"):
                validator.validate_and_extract(archive, root / "out")

    def test_corrupt_member_crc_is_rejected_before_extraction(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = root / "corrupt.zip"
            with zipfile.ZipFile(archive, "w", compression=zipfile.ZIP_STORED) as output:
                output.writestr("payload.txt", "payload-unique")
            raw = archive.read_bytes().replace(b"payload-unique", b"payload-broken")
            archive.write_bytes(raw)
            destination = root / "out"
            with self.assertRaisesRegex(ValueError, "Corrupt ZIP member"):
                validator.validate_and_extract(archive, destination)
            self.assertEqual(list(destination.iterdir()), [])

    def test_total_uncompressed_size_limit_is_enforced(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = self.make_zip(root, [("one.txt", "123"), ("two.txt", "456")])
            original_limit = validator.MAX_TOTAL_UNCOMPRESSED
            try:
                validator.MAX_TOTAL_UNCOMPRESSED = 5
                with self.assertRaisesRegex(ValueError, "uncompressed size limit"):
                    validator.validate_and_extract(archive, root / "out")
            finally:
                validator.MAX_TOTAL_UNCOMPRESSED = original_limit


    def test_fifo_entry_is_rejected(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = root / "fifo.zip"
            info = zipfile.ZipInfo("pipe")
            info.create_system = 3
            info.external_attr = (stat.S_IFIFO | 0o600) << 16
            with zipfile.ZipFile(archive, "w") as output:
                output.writestr(info, "")
            with self.assertRaisesRegex(ValueError, "special file"):
                validator.validate_and_extract(archive, root / "out")

    def test_directory_metadata_without_trailing_slash_is_rejected(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = root / "directory-metadata.zip"
            info = zipfile.ZipInfo("folder")
            info.create_system = 3
            info.external_attr = (stat.S_IFDIR | 0o755) << 16
            with zipfile.ZipFile(archive, "w") as output:
                output.writestr(info, "")
            with self.assertRaisesRegex(ValueError, "trailing slash"):
                validator.validate_and_extract(archive, root / "out")

    def test_regular_file_metadata_with_directory_suffix_is_rejected(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            archive = root / "file-as-directory.zip"
            info = zipfile.ZipInfo("folder/")
            info.create_system = 3
            info.external_attr = (stat.S_IFREG | 0o644) << 16
            with zipfile.ZipFile(archive, "w") as output:
                output.writestr(info, "")
            with self.assertRaisesRegex(ValueError, "regular-file metadata"):
                validator.validate_and_extract(archive, root / "out")


if __name__ == "__main__":
    unittest.main()
