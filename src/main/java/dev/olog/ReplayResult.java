package dev.olog;

import java.util.List;
import java.util.Map;

/**
 * The state machine, the anomalies, and the order it all happened in.
 *
 * @param states    type → id → state
 * @param anomalies sorted by {@code seq}, ascending, stable within a {@code seq}
 * @param timeline  the events, in the order they were folded
 */
public record ReplayResult(
        Map<String, Map<String, EntityState>> states,
        List<Anomaly> anomalies,
        List<Event> timeline) {
}
