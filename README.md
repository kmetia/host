# host

The portable host floor for Clojure/Babashka programs: time and queue
primitives, durable file writes, an EDN store and process-tree management. It
has no sibling dependency; net, mcp, ai, sklop and the kmet application build
on it.

## Namespaces

| Namespace | What it owns |
|---|---|
| `kmet.host.concurrent` | spawn, cancel signals, queues, bounded queues and awaitable batches |
| `kmet.host.edn-store` | EDN settings and credential persistence, deep merge and path expansion |
| `kmet.host.fs` | durable UTF-8 writes, atomic publish and file locking |
| `kmet.host.process` | process-tree collection, killing and shell job control |

The sources are host-portable across babashka, JVM Clojure and Jolt.

## Tests

    bb test
    jolt test

The JVM suite uses `clojure -M:test`.

## License

Copyright © 2026 — present Marko Kocic <marko@euptera.com>

Licensed under the Eclipse Public License 2.0 ([EPL-2.0](LICENSE)).
