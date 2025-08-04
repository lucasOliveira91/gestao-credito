package com.example.gestao_credito.dominio.modelo

import org.springframework.data.annotation.Id
import org.springframework.data.annotation.Version
import org.springframework.data.mongodb.core.mapping.Document
import java.math.BigDecimal

@Document(collection = "parceiros")
data class Parceiro(
    @Id
    val id: String,
    val nome: String,
    val email: String,
    var saldoCredito: BigDecimal = BigDecimal.ZERO,
    
    @Version
    var version: Long = 0
)