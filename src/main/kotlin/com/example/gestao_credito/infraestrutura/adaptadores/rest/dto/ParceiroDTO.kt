package com.example.gestao_credito.infraestrutura.adaptadores.rest.dto

import com.example.gestao_credito.dominio.modelo.Parceiro
import java.math.BigDecimal

data class CriarParceiroRequest(
    val id: String,
    val nome: String,
    val email: String,
    val saldoInicial: BigDecimal = BigDecimal.ZERO
)

data class ParceiroResponse(
    val id: String,
    val nome: String,
    val email: String,
    val saldoCredito: BigDecimal
)

data class SaldoResponse(
    val idParceiro: String,
    val saldoCredito: BigDecimal
)

data class AdicionarCreditosRequest(
    val valor: BigDecimal,
    val descricao: String,
    val idempotencyKey: String? = null
)

data class ConsumirCreditosRequest(
    val valor: BigDecimal,
    val descricao: String,
    val idempotencyKey: String? = null
)

fun CriarParceiroRequest.toDomain(): Parceiro {
    return Parceiro(
        id = this.id,
        nome = this.nome,
        email = this.email,
        saldoCredito = this.saldoInicial
    )
}

fun Parceiro.toResponse(): ParceiroResponse {
    return ParceiroResponse(
        id = this.id,
        nome = this.nome,
        email = this.email,
        saldoCredito = this.saldoCredito
    )
}

fun Parceiro.toSaldoResponse(): SaldoResponse {
    return SaldoResponse(
        idParceiro = this.id,
        saldoCredito = this.saldoCredito
    )
}