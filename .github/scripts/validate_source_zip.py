#!/usr/bin/env python3
"""Validate and safely extract the Jarvis Android source ZIP archive."""

from __future__ import annotations

import pathlib
import stat
import sys
import zipfile

MAX_ENTRIES = 20_000
MAX_ARCHIVE_SIZE = 256 * 1024 * 1024
MAX_TOTAL_UNCOMPRESSED = 1024 * 1024 * 1024
MAX_SINGLE_FILE = 512 * 1024 * 1024
MAX_COMPRESSION_RATIO = 1_000


def validate_and_extract(archive: pathlib.Path, destination: pathlib.Path) -> int:
    archive_size = archive.stat().st_size
    if archive_size > MAX_ARCHIVE_SIZE:
        raise ValueError(f"Source ZIP exceeds the compressed archive size limit: {archive_size}")

    destination = pathlib.Path(destination)
    if destination.is_symlink():
        raise ValueError("Extraction destination must not be a symbolic link.")
    destination = destination.resolve()
    if destination.exists():
        if not destination.is_dir() or any(destination.iterdir()):
            raise ValueError("Extraction destination must be a new or empty directory.")
    else:
        destination.mkdir(parents=True, exist_ok=False)

    with zipfile.ZipFile(archive) as source:
        members = source.infolist()
        if not members:
            raise ValueError("The source ZIP is empty.")
        if len(members) > MAX_ENTRIES:
            raise ValueError(f"Archive has too many entries: {len(members)}")

        # Maps normalized paths to True for directories and False for files.
        seen: dict[str, bool] = {}
        total_uncompressed = 0

        for member in members:
            raw_name = member.orig_filename
            if not raw_name or "\x00" in raw_name or "\\" in raw_name:
                raise ValueError(f"Unsafe archive path: {raw_name!r}")
            if raw_name.startswith("/") or raw_name.startswith("//"):
                raise ValueError(f"Absolute archive path is not allowed: {raw_name!r}")
            if len(raw_name) >= 2 and raw_name[0].isalpha() and raw_name[1] == ":":
                raise ValueError(f"Drive-qualified archive path is not allowed: {raw_name!r}")

            is_directory_name = raw_name.endswith("/")
            trimmed_name = raw_name[:-1] if is_directory_name else raw_name
            parts = trimmed_name.split("/")
            if not trimmed_name or any(part in ("", ".", "..") for part in parts):
                raise ValueError(f"Unsafe or non-canonical archive path: {raw_name!r}")

            mode = member.external_attr >> 16
            file_type = stat.S_IFMT(mode)
            if stat.S_ISLNK(mode) or file_type not in (0, stat.S_IFREG, stat.S_IFDIR):
                raise ValueError(f"Unsupported special file in archive: {raw_name!r}")
            if member.flag_bits & 0x1:
                raise ValueError(f"Encrypted ZIP entries are not supported: {raw_name!r}")

            is_directory = is_directory_name or file_type == stat.S_IFDIR
            if is_directory and member.file_size != 0:
                raise ValueError(f"Directory entry contains file data: {raw_name!r}")
            if is_directory_name and file_type == stat.S_IFREG:
                raise ValueError(f"Directory path has regular-file metadata: {raw_name!r}")
            if not is_directory_name and file_type == stat.S_IFDIR:
                raise ValueError(f"Directory metadata lacks a trailing slash: {raw_name!r}")

            normalized = "/".join(parts).casefold()
            if normalized in seen:
                raise ValueError(f"Duplicate or case-colliding archive path: {raw_name!r}")

            # A file cannot be an ancestor of another entry, regardless of order.
            ancestors = ["/".join(parts[:index]).casefold() for index in range(1, len(parts))]
            for ancestor in ancestors:
                if ancestor in seen and not seen[ancestor]:
                    raise ValueError(f"Archive file is used as a parent directory: {raw_name!r}")
            if not is_directory:
                prefix = normalized + "/"
                if any(existing.startswith(prefix) for existing in seen):
                    raise ValueError(f"Archive file conflicts with an existing child path: {raw_name!r}")

            seen[normalized] = is_directory

            if not is_directory:
                if member.file_size > MAX_SINGLE_FILE:
                    raise ValueError(f"Archive member is too large: {raw_name!r}")
                total_uncompressed += member.file_size
                if total_uncompressed > MAX_TOTAL_UNCOMPRESSED:
                    raise ValueError("Archive exceeds the uncompressed size limit.")
                if member.file_size and member.compress_size == 0:
                    raise ValueError(f"Invalid compressed size for: {raw_name!r}")
                if member.compress_size and member.file_size / member.compress_size > MAX_COMPRESSION_RATIO:
                    raise ValueError(f"Suspicious compression ratio: {raw_name!r}")

            target = (destination / pathlib.Path(*parts)).resolve()
            if target != destination and destination not in target.parents:
                raise ValueError(f"Archive member escapes extraction directory: {raw_name!r}")

        # Read/decompress only after every entry has passed metadata and path checks.
        bad_member = source.testzip()
        if bad_member:
            raise ValueError(f"Corrupt ZIP member: {bad_member}")

        source.extractall(destination)
        return len(members)


def main() -> int:
    if len(sys.argv) != 3:
        print("Usage: validate_source_zip.py ARCHIVE DESTINATION", file=sys.stderr)
        return 2
    try:
        count = validate_and_extract(pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2]))
    except (OSError, ValueError, zipfile.BadZipFile, RuntimeError) as error:
        print(f"Source archive rejected: {error}", file=sys.stderr)
        return 1
    print(f"Validated and extracted {count} source archive entries.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
