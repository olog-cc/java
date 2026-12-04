package dev.olog;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The shared consistency vector — the same expectations as every implementation.
 *
 * <p>Plain {@code main} so it runs with nothing but a JDK:
 *
 * <pre>
 *   ./build.sh          # compile everything and run this
 *   java -cp out:out-test dev.olog.VectorTest [testdata-dir]
 * </pre>
 */
public final class VectorTest {

    private static final String SIMPLE_ONTOLOGY =
            "type\tRequest\n"
            + "enum\tRequest\tstate\tqueued,running,completed\n"
            + "trans\tRequest\tqueued\trunning\n"
            + "trans\tRequest\trunning\tcompleted\n";

    private static int failures = 0;

    public static void main(String[] args) throws Exception {
        Path data = Path.of(args.length > 0 ? args[0] : "testdata");

        consistencyVector(data);
        ontologyValidates(data);
        replayIsDeterministic(data);
        emitThenReplay(data);
        illegalTransitionIsReported(data);
        selfTransitionIsLegal(data);
        danglingLinkIsReported(data);
        anEmptyOntologyIsCasual();

        if (failures > 0) {
            System.out.println(failures + " check(s) failed");
            System.exit(1);
        }
        System.out.println("all checks passed");
    }

    /* ── the checks ──────────────────────────────────────────────────── */

    private static void consistencyVector(Path data) throws Exception {
        Ontology onto = Ontology.parse(read(data.resolve("ontology.tsv")));
        List<Event> events = readEvents(data.resolve("log.jsonl"));
        Map<String, Object> expected = Json.parseObject(read(data.resolve("expected.json")));

        ReplayResult result = Replay.replay(events, onto);

        Map<String, Object> actualStates = new LinkedHashMap<>();
        for (Map.Entry<String, Map<String, EntityState>> typeEntry : result.states().entrySet()) {
            Map<String, Object> bucket = new LinkedHashMap<>();
            for (Map.Entry<String, EntityState> idEntry : typeEntry.getValue().entrySet()) {
                EntityState st = idEntry.getValue();
                Map<String, Object> one = new LinkedHashMap<>();
                one.put("state", st.state());
                one.put("props", st.props());
                bucket.put(idEntry.getKey(), one);
            }
            actualStates.put(typeEntry.getKey(), bucket);
        }
        check("states", expected.get("states"), actualStates);

        @SuppressWarnings("unchecked")
        List<Object> expectedAnomalies = (List<Object>) expected.get("anomalies");
        check("anomaly count", expectedAnomalies.size(), result.anomalies().size());
        for (int i = 0; i < Math.min(expectedAnomalies.size(), result.anomalies().size()); i++) {
            @SuppressWarnings("unchecked")
            Map<String, Object> want = (Map<String, Object>) expectedAnomalies.get(i);
            Anomaly got = result.anomalies().get(i);
            check("anomaly " + i + " seq", want.get("seq"), got.seq());
            check("anomaly " + i + " kind", want.get("kind"), got.kind());
            check("anomaly " + i + " type", want.get("type"), got.type());
            check("anomaly " + i + " id", want.get("id"), got.id());
            check("anomaly " + i + " op", want.get("op"), got.op());
            check("anomaly " + i + " rel", want.get("rel"), got.rel());
            check("anomaly " + i + " target", want.get("target"), got.target());
        }
    }

    private static void ontologyValidates(Path data) throws Exception {
        Path dir = Files.createTempDirectory("olog-java");
        Files.writeString(dir.resolve("ontology.tsv"), read(data.resolve("ontology.tsv")));
        Olog log = Olog.open(dir);
        check("ontology problems", List.of(), log.validate());
    }

    private static void replayIsDeterministic(Path data) throws Exception {
        Ontology onto = Ontology.parse(read(data.resolve("ontology.tsv")));
        List<Event> events = readEvents(data.resolve("log.jsonl"));
        ReplayResult a = Replay.replay(events, onto);
        ReplayResult b = Replay.replay(events, onto);
        check("deterministic anomalies", a.anomalies(), b.anomalies());
        check("deterministic states", a.states(), b.states());
    }

    private static void emitThenReplay(Path data) throws Exception {
        Path dir = Files.createTempDirectory("olog-java");
        Files.writeString(dir.resolve("ontology.tsv"), SIMPLE_ONTOLOGY);

        Olog log = Olog.open(dir, dir.resolve("ontology.tsv"), dir.resolve("olog.log.jsonl"), "r9");
        log.emit("Request", "a", "queued", Map.of("path", "/"));
        log.emit("Request", "a", "running");
        log.emit("Request", "a", "completed", Map.of("code", 200L));

        ReplayResult result = log.replay();
        check("no anomalies", List.of(), result.anomalies());
        check("state", "completed", result.states().get("Request").get("a").state());
        check("prop code", 200L, result.states().get("Request").get("a").props().get("code"));
    }

    private static void illegalTransitionIsReported(Path data) throws Exception {
        Path dir = Files.createTempDirectory("olog-java");
        Files.writeString(dir.resolve("ontology.tsv"), SIMPLE_ONTOLOGY);

        Olog log = Olog.open(dir);
        log.emit("Request", "a", "queued");
        log.emit("Request", "a", "completed"); // queued -> completed is not legal

        ReplayResult result = log.replay();
        check("one anomaly", 1, result.anomalies().size());
        check("kind", Anomaly.ILLEGAL_TRANSITION, result.anomalies().get(0).kind());
        check("seq", 1L, result.anomalies().get(0).seq());
        // the fold does not skip — the state is still applied
        check("state", "completed", result.states().get("Request").get("a").state());
    }

    private static void selfTransitionIsLegal(Path data) throws Exception {
        Path dir = Files.createTempDirectory("olog-java");
        Files.writeString(dir.resolve("ontology.tsv"), SIMPLE_ONTOLOGY
                + "rel\tcaused_by\nrfrom\tcaused_by\tRequest\nrto\tcaused_by\tRequest\n");

        Olog log = Olog.open(dir);
        log.emit("Request", "a", "queued");
        log.emit("Request", "b", "queued");
        log.emit("Request", "a", "running");
        log.link("a", "caused_by", "b");

        ReplayResult result = log.replay();
        check("no anomalies", List.of(), result.anomalies());
    }

    private static void danglingLinkIsReported(Path data) throws Exception {
        Path dir = Files.createTempDirectory("olog-java");
        Files.writeString(dir.resolve("ontology.tsv"), SIMPLE_ONTOLOGY
                + "rel\tcaused_by\nrfrom\tcaused_by\tRequest\nrto\tcaused_by\tRequest\n");

        Olog log = Olog.open(dir);
        log.emit("Request", "a", "queued");
        log.link("a", "caused_by", "ghost");

        ReplayResult result = log.replay();
        check("one anomaly", 1, result.anomalies().size());
        check("kind", Anomaly.DANGLING_LINK, result.anomalies().get(0).kind());
        check("target", "ghost", result.anomalies().get(0).target());
    }

    private static void anEmptyOntologyIsCasual() throws Exception {
        Path dir = Files.createTempDirectory("olog-java");
        // no ontology.tsv at all — and the log file does not exist yet
        Olog log = Olog.open(dir);
        log.emit("Request", "a", "queued");
        log.emit("Request", "a", "running");

        ReplayResult result = log.replay();
        check("no anomalies", List.of(), result.anomalies());
        check("state", "running", result.states().get("Request").get("a").state());
    }

    /* ── helpers ─────────────────────────────────────────────────────── */

    private static String read(Path path) throws Exception {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static List<Event> readEvents(Path path) throws Exception {
        List<Event> events = new ArrayList<>();
        for (String line : read(path).split("\n")) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty()) {
                events.add(Event.fromJson(Json.parseObject(trimmed)));
            }
        }
        return events;
    }

    private static void check(String what, Object want, Object got) {
        if (!Objects.equals(want, got)) {
            failures++;
            System.out.println("FAIL " + what + ": expected " + want + ", got " + got);
        } else {
            System.out.println("ok   " + what);
        }
    }
}
