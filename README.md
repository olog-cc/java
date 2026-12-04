# olog (Java)

> **The log is the state machine.**

olog organizes logs with an **ontology**: every log line is one *typed state
transition* of one entity, and the ontology declares which transitions are legal.
Replay the log and you get a state machine — plus a list of the places where the
code broke its own contract.

- **Spec & downloads:** https://olog.cc
- **The skill:** https://olog.cc/SKILL.md
- **Other implementations:** `olog-cc/{ts,go,python,rust}`

## Install

```xml
<dependency>
  <groupId>dev.olog</groupId>
  <artifactId>olog</artifactId>
  <version>0.1.0</version>
</dependency>
```

**No dependencies.** Not even a JSON library — olog ships its own minimal JSON
reader and writer, because the log format is JSONL and that is the whole reason
there is a library here at all.

## Use

```java
import dev.olog.Olog;
import java.util.Map;

Olog log = Olog.open(Path.of("./olog"));

log.emit("Request", "req-7", "queued", Map.of("method", "GET", "path", "/api/x"));
log.emit("Request", "req-7", "running");
log.emit("Request", "req-7", "completed", Map.of("code", 200L));

ReplayResult result = log.replay();
// result.states().get("Request").get("req-7").state()  == "completed"
// result.anomalies().isEmpty()
```

Five actions: `emit`, `link`, `replay`, `validate`, `open`. No logger object, no
level, no formatter, no global state.

## The directory

```
./olog/
├── ontology.tsv        the ontology
└── olog.log.jsonl      the events — JSONL, one per line, append-only
```

## The ontology

```
type	Request
enum	Request	state	queued,running,completed,failed
trans	Request	queued	running
trans	Request	running	completed
trans	Request	running	failed
```

`trans` is the one directive olog adds to x-cmd's `ondb` vocabulary: it is what
makes a log a state machine.

## Replay

Folding the events in `seq` order gives the states back, and reports what broke:

| Anomaly | What it means |
| --- | --- |
| `illegal_transition` | The code moved an entity somewhere the ontology forbids. |
| `unknown_entity` | An entity appeared without ever being created. |
| `dangling_link` | Something referenced an entity that does not exist yet. |
| `invalid_prop` | The event does not match the ontology's shape. |
| `bad_relation` | The link does not fit the ontology. |

**The fold never skips** — an anomaly is a report, not a rejection. The rest of
the log stays analyzable.

## Test

```sh
./build.sh
```

The suite runs the shared **consistency vector** — the same ontology, the same
log and the same expected result as every other olog implementation. If the
results differ, one of the implementations has drifted.

`build.sh` needs nothing but a JDK (17+): it compiles `src/main/java` and
`src/test/java` with `javac` and runs `dev.olog.VectorTest`. The `pom.xml` is
there for publishing.

> **Status:** this implementation has not been compiled in the environment it was
> written in — no JDK was available there. The other four
> (TypeScript, Go, Python, Rust) all pass their consistency vectors.

## License

Apache-2.0
