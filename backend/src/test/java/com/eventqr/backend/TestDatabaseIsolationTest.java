package com.eventqr.backend;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.sql.DataSource;
import java.sql.Connection;

import static org.assertj.core.api.Assertions.assertThat;

/** Bảo đảm bộ test không bao giờ chạy (và create-drop) trên CSDL thật. */
class TestDatabaseIsolationTest extends RegressionTestSupport {

    @Autowired
    private DataSource dataSource;

    @Test
    void testsAlwaysUseEmbeddedH2() throws Exception {
        try (Connection c = dataSource.getConnection()) {
            assertThat(c.getMetaData().getURL()).startsWith("jdbc:h2:mem:");
        }
    }
}
