package com.aquasense;

import org.junit.jupiter.api.Test;
import com.aquasense.support.PostgresIntegrationTest;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class AquaSenseApplicationTests extends PostgresIntegrationTest {

    @Test
    void contextLoads() {
    }
}