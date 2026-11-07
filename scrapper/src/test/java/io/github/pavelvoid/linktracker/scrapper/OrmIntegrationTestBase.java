package io.github.pavelvoid.linktracker.scrapper;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

public abstract class OrmIntegrationTestBase extends IntegrationTestBase {

    @DynamicPropertySource
    static void ormProps(DynamicPropertyRegistry r) {
        r.add("app.database.access-type", () -> "ORM");
    }
}
