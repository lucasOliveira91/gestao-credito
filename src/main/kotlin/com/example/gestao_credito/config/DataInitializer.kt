package com.example.gestao_credito.config

import com.example.gestao_credito.dominio.modelo.Parceiro
import com.example.gestao_credito.dominio.portas.ParceiroRepositorio
import org.slf4j.LoggerFactory
import org.springframework.boot.CommandLineRunner
import org.springframework.stereotype.Component
import java.math.BigDecimal
import java.util.UUID

@Component
class DataInitializer(private val parceiroRepositorio: ParceiroRepositorio) : CommandLineRunner {
    
    private val logger = LoggerFactory.getLogger(javaClass)
    
    override fun run(vararg args: String) {
        inicializarParceiros()
    }
    
    private fun inicializarParceiros() {
        val parceiros = parceiroRepositorio.listarTodos()
        
        if (parceiros.isEmpty()) {
            logger.info("Inicializando banco de dados com parceiro padrão")
            
            val parceiroPadrao = Parceiro(
                id = UUID.randomUUID().toString(),
                nome = "Banco do Brasil",
                email = "contato@bb.com.br",
                saldoCredito = BigDecimal("10000.00")
            )
            
            parceiroRepositorio.salvar(parceiroPadrao)
            logger.info("Parceiro padrão criado com sucesso: ${parceiroPadrao.nome} (ID: ${parceiroPadrao.id})")
        } else {
            logger.info("Banco de dados já possui ${parceiros.size} parceiros. Pulando inicialização.")
        }
    }
}