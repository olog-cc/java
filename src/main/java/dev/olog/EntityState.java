package dev.olog;

import java.util.Map;

/**
 * The last {@code op} seen for an entity, and its merged properties.
 *
 * @param state the last {@code op}
 * @param props the merged properties
 */
public record EntityState(String state, Map<String, Object> props) {

    public EntityState {
        props = props == null ? Map.of() : props;
    }
}
