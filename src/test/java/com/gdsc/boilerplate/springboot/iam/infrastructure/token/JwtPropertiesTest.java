package com.gdsc.boilerplate.springboot.iam.infrastructure.token;

import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class JwtPropertiesTest {

    @ParameterizedTest
    @CsvSource({"1, 32", "64, 64"})
    void enforcesHs256FloorAndStrongerConfiguredMinimum(int configured, int required) {
        var properties = new JwtProperties();
        properties.setMinSecretBytes(configured);
        properties.setSecretKey("a".repeat(required - 1));
        assertThatIllegalStateException().isThrownBy(properties::validateConfiguration)
            .withMessageContaining(required + " bytes");

        properties.setSecretKey("é".repeat(required / 2));
        properties.validateConfiguration();
    }
}
