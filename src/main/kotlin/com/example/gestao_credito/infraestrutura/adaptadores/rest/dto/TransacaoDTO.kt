package com.example.gestao_credito.infraestrutura.adaptadores.rest.dto

import com.example.gestao_credito.dominio.modelo.StatusTransacao
import com.example.gestao_credito.dominio.modelo.TipoTransacao
import com.example.gestao_credito.dominio.modelo.Transacao
import java.math.BigDecimal
import java.time.LocalDateTime

data class TransacaoResponse(
    val id: String,
    val idParceiro: String,
    val tipo: TipoTransacao,
    val valor: BigDecimal,
    val descricao: String,
    val dataHora: LocalDateTime,
    val status: StatusTransacao
)

data class HistoricoTransacoesResponse(
    val idParceiro: String,
    val transacoes: List<TransacaoResponse>
)

data class VerificarTransacoesPendentesRequest(
    val minutosAntigos: Int = 30
)

data class VerificarTransacoesPendentesResponse(
    val transacoesProcessadas: Int,
    val dataHoraVerificacao: LocalDateTime = LocalDateTime.now()
)

fun Transacao.toResponse(): TransacaoResponse {
    return TransacaoResponse(
        id = this.id,
        idParceiro = this.idParceiro,
        tipo = this.tipo,
        valor = this.valor,
        descricao = this.descricao,
        dataHora = this.dataHora,
        status = this.status
    )
}

fun List<Transacao>.toHistoricoResponse(idParceiro: String): HistoricoTransacoesResponse {
    return HistoricoTransacoesResponse(
        idParceiro = idParceiro,
        transacoes = this.map { it.toResponse() }
    )
}