package com.example.gestao_credito

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.scheduling.annotation.EnableScheduling

@SpringBootApplication
@EnableScheduling
class GestaoCreditoApplication

fun main(args: Array<String>) {
	runApplication<GestaoCreditoApplication>(*args)
}
