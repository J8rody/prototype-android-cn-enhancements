#pragma once

namespace startup_logo {
inline char LowerAscii(char c) { return c >= 'A' && c <= 'Z' ? char(c + ('a' - 'A')) : c; }

inline bool ShouldSkip(const char* filename, bool enabled) {
    if (!enabled || !filename || !*filename) return false;
    // The engine's exact startup asset, confirmed in movies.rcf and its frontend string table.
    // Directory separators/case may vary. No wildcard, substring or general movie filtering.
    const char* leaf = filename;
    for (const char* c = filename; *c; ++c) if (*c == '/' || *c == char(92)) leaf = c + 1;
    const char* expected = "activisionradicallogos.bik";
    while (*expected && *leaf && LowerAscii(*leaf) == *expected) { ++leaf; ++expected; }
    return !*expected && !*leaf;
}
} // namespace startup_logo
