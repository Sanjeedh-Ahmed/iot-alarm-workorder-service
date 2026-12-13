package com.marinatower;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/** The whole application starts, including schema.sql and data.sql on MySQL. */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class MarinaTowerApplicationTests {

	@Test
	void contextLoads() {
	}

}
