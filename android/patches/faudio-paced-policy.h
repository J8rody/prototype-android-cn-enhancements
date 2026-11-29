/* ProtoRE experimental queue-target policy, 2026-11-24. No sample-rate change.
 * Shared by the Android mixer and host policy tests. No platform dependencies. */
#ifndef PROTORE_FAUDIO_PACED_POLICY_H
#define PROTORE_FAUDIO_PACED_POLICY_H

/* Environment failure/invalid configuration must retain the original target. */
static unsigned int FAudio_PacedTargetQuanta(const char *value)
{
    if (value != 0 && value[0] != '\0' && value[1] == '\0')
    {
        if (value[0] == '3') return 3;
        if (value[0] == '4') return 4;
    }
    return 6;
}

/* Preserve the original clock-following controller, changing only its target.
 * The ring is bounded to 24 quanta; arithmetic stays well within signed int. */
static unsigned int FAudio_PacedStepPercent(unsigned int fill, unsigned int quantum, unsigned int target)
{
    int error = ((int) fill - (int) (target * quantum)) / (int) quantum;
    int pct = 100 + error * 5;
    if (pct < 75) pct = 75;
    if (pct > 125) pct = 125;
    return (unsigned int) pct;
}
#endif
