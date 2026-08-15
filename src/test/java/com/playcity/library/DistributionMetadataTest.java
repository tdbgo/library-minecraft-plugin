package com.playcity.library;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DistributionMetadataTest {

    @Test
    void descriptorDeclaresMariaDbAsAnExternalPaperLibrary() throws IOException {
        String descriptor = resourceText("plugin.yml");

        assertTrue(descriptor.contains("version: 0.3.5"));
        assertTrue(descriptor.contains("libraries:"));
        assertTrue(descriptor.contains("org.mariadb.jdbc:mariadb-java-client:3.5.2"));
    }

    @Test
    void distributionLicenseResourcesArePackaged() {
        List<String> resources = List.of(
                "META-INF/LICENSE-Library.txt",
                "META-INF/NOTICE-Library.txt",
                "META-INF/THIRD_PARTY_NOTICES.md",
                "META-INF/licenses/Library/Apache-2.0.txt",
                "META-INF/licenses/Library/BSD-2-Clause-pgJDBC.txt",
                "META-INF/licenses/Library/BSD-3-Clause-Zentus.txt",
                "META-INF/licenses/Library/MIT-SLF4J.txt",
                "META-INF/licenses/Library/MIT-Checker-Qual.txt",
                "META-INF/licenses/Library/NOTICE-sqlite-jdbc.txt"
        );

        for (String resource : resources) {
            assertNotNull(getClass().getClassLoader().getResource(resource), resource);
        }
    }

    private String resourceText(String name) throws IOException {
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(name)) {
            assertNotNull(input, name);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
