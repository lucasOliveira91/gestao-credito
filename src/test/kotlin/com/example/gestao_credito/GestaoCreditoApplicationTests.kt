package com.example.gestao_credito

import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import com.example.gestao_credito.config.VeryMinimalTestConfig
import org.springframework.context.annotation.Import

@SpringBootTest(
	classes = [VeryMinimalTestConfig::class]
)
@ActiveProfiles("test")
class GestaoCreditoApplicationTests {

	@Test
	fun contextLoads() {
	}

}
