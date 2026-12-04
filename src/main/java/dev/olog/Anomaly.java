package dev.olog;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A contract violation found while folding.
 *
 * <p>{@code detail} is human-readable and is <strong>not</strong> normative;
 * the fields around it are.
 *
 * @param seq    the event's seq; for the "missing required property" case, the entity's last event
 * @param kind   what kind of contract was broken
 * @param type   the subject entity's type
 * @param id     the subject entity's id
 * @param op     the event's op
 * @param rel    the relation, when the anomaly is about a link; empty otherwise
 * @param target the link target, when the anomaly is about a link; empty otherwise
 * @param detail human-readable, not normative
 */
public record Anomaly(
        long seq,
        String kind,
        String type,
        String id,
        String op,
        String rel,
        String target,
        String detail) {

    public static final String ILLEGAL_TRANSITION = "illegal_transition";
    public static final String UNKNOWN_ENTITY = "unknown_entity";
    public static final String DANGLING_LINK = "dangling_link";
    public static final String INVALID_PROP = "invalid_prop";
    public static final String BAD_RELATION = "bad_relation";

    /** The normative fields — everything but the prose. */
    public Map<String, Object> toJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("seq", seq);
        m.put("kind", kind);
        m.put("type", type);
        m.put("id", id);
        m.put("op", op);
        m.put("rel", rel);
        m.put("target", target);
        return m;
    }
}
