package com.example.gestao_credito.config

import org.springframework.context.annotation.Configuration
import org.springframework.data.mongodb.repository.config.EnableMongoRepositories

@Configuration
@EnableMongoRepositories(basePackages = ["com.example.gestao_credito.infraestrutura.adaptadores.repositorios"])
class MongoConfig