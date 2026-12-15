package com.aquasense.support;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import java.io.IOException;

final class EmbeddedPostgresSupport {

    private static volatile EmbeddedPostgres instance;

    private EmbeddedPostgresSupport() {
    }

    static EmbeddedPostgres postgres() throws IOException {
        if (instance == null) {
            synchronized (EmbeddedPostgresSupport.class) {
                if (instance == null) {
                    System.setProperty("zonky.test.postgres.start.wait.timeout.millis", "60000");
                    instance = EmbeddedPostgres.builder().start();
                }
            }
        }
        return instance;
    }
}