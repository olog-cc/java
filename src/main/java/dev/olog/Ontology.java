package dev.olog;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The ontology — a flat TSV of typed rules.
 *
 * <p>The {@code req} / {@code forbid} / {@code enum} / {@code rel} / {@code rfrom}
 * / {@code rto} vocabulary is inherited from x-cmd's {@code ondb} module;
 * {@code trans} is the one thing olog adds, because it is the one thing that
 * makes a log a state machine.
 */
public final class Ontology {

    /** One concept. */
    public static final class TypeSpec {
        public final String name;
        /** The declared state vocabulary ({@code enum <T> state …}). */
        public final List<String> states = new ArrayList<>();
        /** Required properties, checked on the entity's merged props after the fold. */
        public final List<String> req = new ArrayList<>();
        /** Forbidden properties, checked on every event. */
        public final List<String> forbid = new ArrayList<>();
        /** Allowed values, checked whenever the property appears on an event. */
        public final Map<String, List<String>> enums = new LinkedHashMap<>();
        /** Legal transitions: {@code [from, to]}. {@code from} may be {@code *}. */
        public final List<String[]> trans = new ArrayList<>();
        /** Derived: the states that are a {@code from} but never a {@code to}. */
        public List<String> initial = new ArrayList<>();

        public TypeSpec(String name) {
            this.name = name;
        }

        /** A type has a state machine only if it has transitions. */
        public boolean hasStateMachine() {
            return !trans.isEmpty();
        }
    }

    /** One relation. */
    public static final class RelSpec {
        public final String name;
        /** Allowed subject types. */
        public final List<String> from = new ArrayList<>();
        /** Allowed object types. */
        public final List<String> to = new ArrayList<>();

        public RelSpec(String name) {
            this.name = name;
        }
    }

    public final Map<String, TypeSpec> types = new LinkedHashMap<>();
    public final Map<String, RelSpec> rels = new LinkedHashMap<>();

    /**
     * Initial states are derived, not declared: the states that appear as a
     * {@code from} in some transition but never as a {@code to}. {@code *} is not
     * a state.
     */
    public static List<String> deriveInitial(TypeSpec t) {
        List<String> tos = new ArrayList<>();
        List<String> froms = new ArrayList<>();
        for (String[] tr : t.trans) {
            tos.add(tr[1]);
            if (!"*".equals(tr[0]) && !froms.contains(tr[0])) {
                froms.add(tr[0]);
            }
        }
        List<String> initial = new ArrayList<>();
        for (String f : froms) {
            if (!tos.contains(f)) {
                initial.add(f);
            }
        }
        java.util.Collections.sort(initial);
        return initial;
    }

    /**
     * Parse an ontology.
     *
     * <p>Directives may appear in any order; a type referenced before it is
     * declared is created on the spot.
     */
    public static Ontology parse(String text) {
        Ontology o = new Ontology();

        for (String raw : text.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            String[] f = line.split("[ \t]+");
            if (f.length == 0 || f[0].isEmpty()) {
                continue;
            }

            switch (f[0]) {
                case "type":
                    o.typeSpec(f[1]);
                    break;
                case "enum": {
                    TypeSpec t = o.typeSpec(f[1]);
                    String prop = f[2];
                    List<String> values = new ArrayList<>();
                    if (f.length > 3) {
                        for (String v : f[3].split(",")) {
                            String v2 = v.trim();
                            if (!v2.isEmpty()) {
                                values.add(v2);
                            }
                        }
                    }
                    if ("state".equals(prop)) {
                        t.states.clear();
                        t.states.addAll(values);
                    } else {
                        t.enums.put(prop, values);
                    }
                    break;
                }
                case "trans": {
                    TypeSpec t = o.typeSpec(f[1]);
                    t.trans.add(new String[] {f[2], f[3]});
                    break;
                }
                case "req":
                    o.typeSpec(f[1]).req.add(f[2]);
                    break;
                case "forbid":
                    o.typeSpec(f[1]).forbid.add(f[2]);
                    break;
                case "rel":
                    o.relSpec(f[1]);
                    break;
                case "rfrom":
                    o.relSpec(f[1]).from.add(f[2]);
                    break;
                case "rto":
                    o.relSpec(f[1]).to.add(f[2]);
                    break;
                default:
                    // unknown directives are ignored, not fatal
                    break;
            }
        }

        for (TypeSpec t : o.types.values()) {
            t.initial = deriveInitial(t);
        }
        return o;
    }

    /** Check the ontology is coherent. Returns the problems found; empty means it is fine. */
    public List<String> validate() {
        List<String> problems = new ArrayList<>();

        for (TypeSpec t : types.values()) {
            if (t.trans.isEmpty() && !t.states.isEmpty()) {
                problems.add("type " + t.name
                        + " declares a state vocabulary but no transition — it has no state machine");
            }
            for (String[] tr : t.trans) {
                if (!"*".equals(tr[0]) && !t.states.isEmpty() && !t.states.contains(tr[0])) {
                    problems.add("type " + t.name + " has a transition from \"" + tr[0]
                            + "\", which is not in its state vocabulary");
                }
                if (!t.states.isEmpty() && !t.states.contains(tr[1])) {
                    problems.add("type " + t.name + " has a transition to \"" + tr[1]
                            + "\", which is not in its state vocabulary");
                }
            }
            if (new java.util.HashSet<>(t.states).size() != t.states.size()) {
                problems.add("type " + t.name + " has duplicate states in its vocabulary");
            }
            if (!t.trans.isEmpty() && t.initial.isEmpty()) {
                problems.add("type " + t.name
                        + " has transitions but no initial state — every entity would be an unknown_entity");
            }
        }

        for (RelSpec r : rels.values()) {
            for (String t : r.from) {
                if (!types.containsKey(t)) {
                    problems.add("relation " + r.name + " allows subject type " + t
                            + ", which is not declared");
                }
            }
            for (String t : r.to) {
                if (!types.containsKey(t)) {
                    problems.add("relation " + r.name + " allows target type " + t
                            + ", which is not declared");
                }
            }
        }

        return problems;
    }

    private TypeSpec typeSpec(String name) {
        TypeSpec t = types.get(name);
        if (t == null) {
            t = new TypeSpec(name);
            types.put(name, t);
        }
        return t;
    }

    private RelSpec relSpec(String name) {
        RelSpec r = rels.get(name);
        if (r == null) {
            r = new RelSpec(name);
            rels.put(name, r);
        }
        return r;
    }

    /** The allowed values of a property, or null. */
    public static List<String> valuesOf(Ontology.TypeSpec t, String prop) {
        return t.enums.get(prop);
    }

    @Override
    public String toString() {
        return "Ontology{types=" + types.keySet() + ", rels=" + rels.keySet() + "}";
    }

    static List<String> listOf(String... values) {
        return new ArrayList<>(Arrays.asList(values));
    }
}
