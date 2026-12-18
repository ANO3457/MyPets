package com.mayk.sinek;

import org.junit.jupiter.api.Test;

/** Runs the standalone regression suite inside NeoForge's JUnit launch. */
class PetJobRegressionTest {
    @Test
    void petJobRegression() throws Exception {
        PetJobRegression.main(new String[0]);
    }
}
