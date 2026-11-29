"""Check APK install-time layout rules missed by payload/signature comparison.

For these targetSdk 35 APKs, resources.arsc must be stored and four-byte aligned.
zipalign does not decompress deflated resource tables, so its success alone is
insufficient. --repair-output preserves payloads and changes resource ZIP storage;
the resulting unsigned archive still needs zipalign, signing, and this check.
"""
from __future__ import annotations

import argparse
import copy
import hashlib
import json
import re
import struct
import zipfile
import zlib
from pathlib import Path


def is_signature(name: str) -> bool:
    return bool(re.fullmatch(r"META-INF/(?:MANIFEST\.MF|[^/]+\.(?:SF|RSA|DSA|EC))", name, re.I))


def data_position(path: Path, info: zipfile.ZipInfo) -> tuple[int, int]:
    with path.open("rb") as stream:
        stream.seek(info.header_offset)
        header = stream.read(30)
    if len(header) != 30 or header[:4] != b"PK\x03\x04":
        raise ValueError(f"Invalid local ZIP header: {info.filename}")
    name_length, extra_length = struct.unpack_from("<HH", header, 26)
    return info.header_offset + 30 + name_length + extra_length, struct.unpack_from("<H", header, 8)[0]


def inspect_apk(path: Path, baseline: Path | None = None,
                allowed_changes: tuple[str, ...] = (), allowed_additions: tuple[str, ...] = ()) -> dict:
    errors = []
    with zipfile.ZipFile(path) as archive:
        if len(archive.namelist()) != len(set(archive.namelist())):
            errors.append("Duplicate ZIP entry names")
        bad_crc = archive.testzip()
        if bad_crc:
            errors.append(f"CRC failure: {bad_crc}")
        table = archive.getinfo("resources.arsc")
        offset, local_method = data_position(path, table)
        if table.compress_type != zipfile.ZIP_STORED or local_method != zipfile.ZIP_STORED:
            errors.append("resources.arsc is compressed: Android targetSdk >= 30 rejects this layout (-124)")
        if offset % 4:
            errors.append("resources.arsc is not aligned on a 4-byte boundary (-124)")
        dex_files = []
        for entry in archive.infolist():
            if re.fullmatch(r"classes(?:[2-9][0-9]*)?\.dex", entry.filename):
                dex = archive.read(entry)
                valid = len(dex) >= 112 and dex[:4] == b"dex\n" and (
                    struct.unpack_from("<I", dex, 32)[0] == len(dex)
                    and struct.unpack_from("<I", dex, 8)[0] == zlib.adler32(dex[12:]) & 0xFFFFFFFF
                    and dex[12:32] == hashlib.sha1(dex[32:]).digest()
                )
                if not valid:
                    errors.append(f"Invalid DEX header/checksum: {entry.filename}")
                dex_files.append({"name": entry.filename, "header_and_checksums_valid": valid})
        if not dex_files:
            errors.append("APK has no classes.dex")
        comparison = None
        if baseline:
            with zipfile.ZipFile(baseline) as original:
                names = {name for name in archive.namelist() if not is_signature(name)}
                old_names = {name for name in original.namelist() if not is_signature(name)}
                added = sorted(names - old_names)
                removed = sorted(old_names - names)
                if set(added) - set(allowed_additions) or removed:
                    errors.append("APK payload membership differs from baseline")
                changed = sorted(name for name in names & old_names
                                 if archive.read(name) != original.read(name))
                unexpected = set(changed) - set(allowed_changes)
                if unexpected:
                    errors.append(f"Unexpected baseline changes: {sorted(unexpected)}")
                natives = [name for name in names & old_names if name.endswith(".so")]
                comparison = {"baseline": str(baseline), "changed_payloads": changed,
                              "added_payloads": added, "removed_payloads": removed,
                              "identical_payloads": len(names & old_names) - len(changed),
                              "native_libraries_identical": all(name not in changed for name in natives),
                              "native_library_count": len(natives)}
    return {"apk": str(path), "apk_sha256": hashlib.sha256(path.read_bytes()).hexdigest(),
            "bytes": path.stat().st_size, "resources_arsc_compression": table.compress_type,
            "resources_arsc_data_offset": offset, "resources_arsc_alignment_remainder": offset % 4,
            "dex": dex_files, "baseline_comparison": comparison, "errors": errors,
            "install_layout_checks_passed": not errors,
            "signature_check": "separate apksigner verification required",
            "device_installation": "not established by this static check"}


def repair_resource_storage(source: Path, output: Path) -> dict:
    if output.exists() or source.resolve() == output.resolve():
        raise FileExistsError("Refusing to overwrite APK")
    with zipfile.ZipFile(source) as original:
        if len(original.namelist()) != len(set(original.namelist())):
            raise ValueError("Duplicate ZIP entries")
        if original.getinfo("resources.arsc").compress_type == zipfile.ZIP_STORED:
            raise ValueError("Resource table is already stored; inspect the actual failure instead")
        with zipfile.ZipFile(output, "w") as result:
            for entry in original.infolist():
                if is_signature(entry.filename):
                    continue
                target = copy.copy(entry)
                if target.filename == "resources.arsc":
                    target.compress_type = zipfile.ZIP_STORED
                result.writestr(target, original.read(entry))
    with zipfile.ZipFile(source) as original, zipfile.ZipFile(output) as result:
        expected_names = {name for name in original.namelist() if not is_signature(name)}
        if set(result.namelist()) != expected_names:
            raise ValueError("Unexpected payload membership change")
        for name in expected_names:
            if original.read(name) != result.read(name):
                raise ValueError(f"Repair changed payload bytes: {name}")
    return {"source": str(source), "output": str(output),
            "all_payload_bytes_identical": True, "resources_arsc_compression_changed": "DEFLATED -> STORED",
            "next_required_steps": ["zipalign", "sign with existing certificate", "verify final layout and signature"]}


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    parser.add_argument("--report", type=Path)
    parser.add_argument("--baseline", type=Path)
    parser.add_argument("--allow-changed", action="append", default=[])
    parser.add_argument("--allow-added", action="append", default=[])
    parser.add_argument("--repair-output", type=Path)
    args = parser.parse_args()
    if args.repair_output:
        report = repair_resource_storage(args.apk, args.repair_output)
    else:
        report = inspect_apk(args.apk, args.baseline, tuple(args.allow_changed), tuple(args.allow_added))
    if args.report:
        args.report.write_text(json.dumps(report, ensure_ascii=False, indent=2), "utf-8")
    print(json.dumps(report, ensure_ascii=True, indent=2))
    if report.get("errors"):
        raise SystemExit(1)


if __name__ == "__main__":
    main()
