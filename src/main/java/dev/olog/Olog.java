package dev.olog;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The log — a directory with an ontology and a JSONL file.
 *
 * <pre>
 * &lt;dir&gt;/ontology.tsv        the ontology
 * &lt;dir&gt;/olog.log.jsonl      the events, one per line, append-only
 * </pre>
 */
public final class Olog {

    private final Path dir;
    private final Path ontologyPath;
    private final Path logPath;
    private String run = "run";
    private Ontology ontology = new Ontology();
    private final List<Event> events = new ArrayList<>();
    private long nextSeq = 0;

    private Olog(Path dir, Path ontologyPath, Path logPath) {
        this.dir = dir;
        this.ontologyPath = ontologyPath;
        this.logPath = logPath;
    }

    /** Open a log directory. The ontology may be empty — {@link #validate()} will say so. */
    public static Olog open(Path dir) throws IOException {
        Olog log = new Olog(dir, dir.resolve("ontology.tsv"), dir.resolve("olog.log.jsonl"));
        log.reload();
        return log;
    }

    /** Open with explicit paths and a replay unit. */
    public static Olog open(Path dir, Path ontologyPath, Path logPath, String run) throws IOException {
        Olog log = new Olog(dir, ontologyPath, logPath);
        log.run = run;
        log.reload();
        return log;
    }

    /** Read the ontology and the events from disk. */
    public void reload() throws IOException {
        String text = "";
        if (Files.exists(ontologyPath)) {
            text = Files.readString(ontologyPath, StandardCharsets.UTF_8);
        }
        ontology = Ontology.parse(text);

        events.clear();
        nextSeq = 0;
        if (!Files.exists(logPath)) {
            return;
        }
        for (String line : Files.readAllLines(logPath, StandardCharsets.UTF_8)) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            Event e = Event.fromJson(Json.parseObject(trimmed));
            events.add(e);
            if (e.seq() >= nextSeq) {
                nextSeq = e.seq() + 1;
            }
        }
    }

    /** The events, in file order. */
    public List<Event> events() {
        return List.copyOf(events);
    }

    /** The replay unit. */
    public String run() {
        return run;
    }

    public void run(String run) {
        this.run = run;
    }

    /**
     * Append one event.
     *
     * <p>{@code props} are the facts; {@code links} are the relationships to
     * other entities. There is no level, no message, no context — the event
     * names a state.
     */
    public Event emit(String type, String id, String op) throws IOException {
        return emitWith(type, id, op, Map.of(), Map.of());
    }

    /** Append one event with facts. */
    public Event emit(String type, String id, String op, Map<String, Object> props) throws IOException {
        return emitWith(type, id, op, props, Map.of());
    }

    /** Append one event with facts and relationships. */
    public Event emitWith(
            String type,
            String id,
            String op,
            Map<String, Object> props,
            Map<String, List<String>> links) throws IOException {
        Event e = new Event(nextSeq, System.currentTimeMillis(), run, type, id, op, props, links);
        nextSeq++;
        append(e);
        return e;
    }

    /**
     * Record a relationship between two entities.
     *
     * <p>The subject's state does not change: the event's {@code op} is the state
     * it is already in, which is always a legal self-transition.
     */
    public Event link(String from, String rel, String to) throws IOException {
        Event subject = find(from);
        if (subject == null) {
            throw new IllegalArgumentException("link: no entity with id \"" + from + "\"");
        }
        Map<String, List<String>> links = new LinkedHashMap<>();
        links.put(rel, List.of(to));
        return emitWith(subject.type(), subject.id(), subject.op(), Map.of(), links);
    }

    /** Fold the log into a state machine. */
    public ReplayResult replay() {
        return Replay.replay(events, ontology);
    }

    /** The problems in the ontology itself. Empty means it is coherent. */
    public List<String> validate() {
        return ontology.validate();
    }

    /** The entity with this id, in any type — its current state. */
    public Event find(String id) {
        Event found = null;
        for (Event e : events) {
            if (e.id().equals(id)) {
                found = e;
            }
        }
        return found;
    }

    private void append(Event e) throws IOException {
        if (logPath.getParent() != null) {
            Files.createDirectories(logPath.getParent());
        }
        String line = Json.write(e.toJson()) + "\n";
        Files.writeString(logPath, line, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        events.add(e);
    }
}
