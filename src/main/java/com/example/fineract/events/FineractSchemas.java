package com.example.fineract.events;

import org.apache.avro.Schema;
import org.apache.avro.AvroRuntimeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Fineract's Avro schemas, loaded from {@code classpath:avro/}.
 *
 * <p>They are vendored rather than depended on: {@code fineract-avro-schemas} is
 * not published to Maven Central, it exists only inside the platform's own
 * distribution. The copies here are Fineract's files with its build-time
 * {@code bigdecimal} template resolved inline, which is the substitution its
 * Gradle build performs before compiling them.
 *
 * <p>The schemas reference each other across files and Avro has no import
 * statement, so a parser only accepts a schema once every type it names is
 * already known. Rather than hand-maintain a load order for ninety-five files,
 * this resolves it: parse what parses, repeat, and stop when a full pass adds
 * nothing. Each attempt uses a fresh parser seeded with the types resolved so
 * far, so a failed attempt cannot leave half a definition behind.
 */
@Component
public class FineractSchemas {

    private static final Logger log = LoggerFactory.getLogger(FineractSchemas.class);

    private static final String LOCATION = "classpath*:avro/**/*.avsc";

    /** The message envelope every event is wrapped in. */
    public static final String ENVELOPE = "org.apache.fineract.avro.MessageV1";

    private final Map<String, Schema> byFullName;

    public FineractSchemas() {
        this.byFullName = resolve(load());
        if (!byFullName.containsKey(ENVELOPE)) {
            throw new IllegalStateException("Envelope schema " + ENVELOPE + " not found on the classpath");
        }
        log.info("Loaded {} Fineract Avro schemas", byFullName.size());
    }

    /** @return the schema for a fully-qualified name, e.g. from the envelope's {@code dataschema}. */
    public Optional<Schema> find(String fullName) {
        return Optional.ofNullable(byFullName.get(fullName));
    }

    public Schema envelope() {
        return byFullName.get(ENVELOPE);
    }

    public int size() {
        return byFullName.size();
    }

    private static List<String> load() {
        try {
            Resource[] resources = new PathMatchingResourcePatternResolver().getResources(LOCATION);
            List<String> contents = new ArrayList<>(resources.length);
            for (Resource resource : resources) {
                try (var in = resource.getInputStream()) {
                    contents.add(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                }
            }
            if (contents.isEmpty()) {
                throw new IllegalStateException("No Avro schemas found at " + LOCATION);
            }
            return contents;
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read Fineract Avro schemas", e);
        }
    }

    private static Map<String, Schema> resolve(List<String> sources) {
        Map<String, Schema> known = new LinkedHashMap<>();
        List<String> pending = new ArrayList<>(sources);

        while (!pending.isEmpty()) {
            List<String> stillPending = new ArrayList<>();

            for (String source : pending) {
                Schema.Parser parser = new Schema.Parser().addTypes(known);
                try {
                    parser.parse(source);
                    known.putAll(parser.getTypes());
                } catch (AvroRuntimeException e) {
                    // A name it depends on is not defined yet. Avro reports this as
                    // SchemaParseException or AvroTypeException depending on where
                    // the reference sits, so catch their common parent rather than
                    // guessing which one a given file will produce.
                    stillPending.add(source);
                }
            }

            if (stillPending.size() == pending.size()) {
                throw new IllegalStateException(
                        "Could not resolve " + stillPending.size() + " Avro schema(s); "
                                + "a referenced type is missing from classpath:avro/");
            }
            pending = stillPending;
        }
        return Map.copyOf(known);
    }
}
