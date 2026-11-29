# Launcher archive import dependencies

The v0.63 APK builds its own small JNI bridge with pinned libarchive 3.8.11 and liblzma 5.8.4. Source archives and SHA256 values are fixed in DEPENDENCIES.json. The build validates both archives before using their extracted source trees.

Run VinTeRuS-proto-re-47bfe9b/android/build_archive_import.ps1 on the current Windows workspace to build ARM64 Android API 26. The default output is ../build/archive-import-arm64/native/libprotoarchive.so. CMakeLists.txt and archive_bridge.c are under the project's src/native/archive_import directory. The final APK is packaged by ../../apk/build_radar_import_v063.ps1.

This component is read-only. Java MultiArchive controls all destination files, path checks, quotas and staging cleanup. ZIP uses Java's streaming ZIP reader; 7z and RAR4/5 use the native reader. Games, driver packages and save packages share this extraction policy.

The Android native build links liblzma and platform zlib. Optional BZip2, LZ4 and Zstandard codecs and decryption libraries are not enabled. Single unencrypted archives using common ZIP Deflate/Store, 7z LZMA/LZMA2 and RAR algorithms are the intended inputs. Password-protected, split/multi-volume archives and uncommon optional codecs are not a supported promise; errors must be reported without switching the active game directory.

The source and binary license notices are generated into android/third_party/archive-import-notices.txt and packaged at assets/licenses/archive-import.txt.

The earlier libarchive-android AAR research was not adopted and is not part of the APK. Host tests compile the actual production JNI bridge against the Windows system libarchive 3.8.9; the Android decoder is separately compiled against 3.8.11. This distinction is recorded in the delivery evidence. Neither host-native tests nor ZIP64-header fixtures substitute for testing Android's file picker or multi-GB game packages on a device.
