// Freestanding test: the production filter has no platform/library dependency.
#include "../startup_logo_policy.h"

int main() {
    const char* positive[] = {
        "movies/activisionRadicalLogos.bik", R"(movies\activisionRadicalLogos.bik)",
        "ACTIVISIONRADICALLOGOS.BIK", "activisionRadicalLogos.bik",
        "/storage/emulated/0/Prototype/movies/activisionRadicalLogos.bik",
        R"(E:\Prototype\movies\activisionRadicalLogos.bik)"
    };
    for (const char* name : positive) {
        if (!startup_logo::ShouldSkip(name, true)) return 1;
        if (startup_logo::ShouldSkip(name, false)) return 2;
    }
    const char* negative[] = {
        nullptr, "", "movies/", "movies/attract.bik",
        "movies/fe_ambientMovie_start.bik", "movies/fe_ambientMovie_1.bik",
        "movies/NIS_0_1_FMV.bik", "movies/NIS_0_2_closing.bik",
        "movies/NIS_0_2_fullcircle.bik", "movies/NIS_10-3a.bik",
        "movies/woi/woi_node_001.bik", "movies/woi/woi_node_999.bik",
        "movies/not_activisionRadicalLogos.bik", "movies/activisionRadicalLogos.bik.backup",
        "movies/activisionRadicalLogos.bik/other.bik", "movies/activisionRadicalLogos.bik/",
        "movies/activisionRadicalLogos.bikx", "movies/activisionRadicalLogos",
        "movies/activisionRadicalLogos.bik "
    };
    for (const char* name : negative) {
        if (startup_logo::ShouldSkip(name, true)) return 3;
        if (startup_logo::ShouldSkip(name, false)) return 4;
    }
    return 0;
}
