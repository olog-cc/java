package dev.olog;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The event — one line of JSONL.
 *
 * <p>There is no level, no logger name, no MDC, no message. An event names an
 * entity, the transition it made, the facts about it, and the entities it is
 * related to.
 *
 * @param seq   monotonic within the log file; this is the replay order
 * @param ts    epoch milliseconds
 * @param run   the replay unit — one request, one build, one session
 * @param type  a type declared in the ontology
 * @param id    entity id, unique within {@code type}
 * @param op    the transition; the entity's new state is {@code op}
 * @param props the facts
 * @param links the relationships; the emitting entity is the subject
 */
public record Event(
        long seq,
        long ts,
        String run,
        String type,
        String id,
        String op,
        Map<String, Object> props,
        Map<String, List<String>> links) {

    public Event {
        props = props == null ? Map.of() : props;
        links = links == null ? Map.of() : links;
    }

    public static Event of(long seq, String run, String type, String id, String op) {
        return new Event(seq, 0L, run, type, id, op, Map.of(), Map.of());
    }

    /** The event as it is written to disk — no empty fields. */
    public Map<String, Object> toJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("seq", seq);
        m.put("ts", ts);
        m.put("run", run);
        m.put("type", type);
        m.put("id", id);
        m.put("op", op);
        if (!props.isEmpty()) {
            m.put("props", props);
        }
        if (!links.isEmpty()) {
            m.put("links", links);
        }
        return m;
    }

    @SuppressWarnings("unchecked")
    public static Event fromJson(Map<String, Object> m) {
        return new Event(
                Json.asLong(m.get("seq")),
                Json.asLong(m.get("ts")),
                Json.asString(m.get("run")),
                Json.asString(m.get("type")),
                Json.asString(m.get("id")),
                Json.asString(m.get("op")),
                (Map<String, Object>) m.getOrDefault("props", Map.of()),
                (Map<String, List<String>>) m.getOrDefault("links", Map.of()));
    }
}
