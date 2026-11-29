#pragma once

#include <algorithm>
#include <cmath>
#include <cstdint>

namespace dxvk {

  /** Applies the launcher gamma adjustment after the game's own gamma ramp. 100 is an exact identity. */
  inline uint16_t ApplyOutputGamma(uint16_t sample, int gammaPercent) {
    gammaPercent = std::clamp(gammaPercent, 50, 300);
    if (gammaPercent == 100 || sample == 0 || sample == UINT16_MAX)
      return sample;

    const double normalized = double(sample) / double(UINT16_MAX);
    const double exponent = 100.0 / double(gammaPercent);
    return uint16_t(std::lround(std::pow(normalized, exponent) * double(UINT16_MAX)));
  }

}
